import io
from typing import Any, Dict, List, Optional
import numpy as np
import rasterio
from rasterio.io import MemoryFile
from rasterio.mask import mask as rasterio_mask
from shapely.geometry import shape, mapping, Point


def validate_crs(crs: Optional[str]) -> str:
    if not crs or not crs.strip():
        raise ValueError("Raster CRS is missing or empty")
    norm = crs.strip().upper()
    if not (norm.startswith("EPSG:") or "WGS" in norm):
        raise ValueError(f"Unsupported or unrecognized CRS: {crs}")
    return norm


def process_geotiff_bytes(
    geotiff_bytes: bytes,
    red_band_index: int = 1,
    nir_band_index: int = 2,
    scl_band_index: Optional[int] = 3,
    boundary_geojson: Optional[Dict[str, Any]] = None,
) -> Dict[str, Any]:
    """
    Opens a real multi-band GeoTIFF using rasterio, extracts CRS, clips to boundary_geojson
    if provided, masks clouds via SCL band, handles NoData, computes NDVI, and writes an
    output single-band float32 NDVI GeoTIFF.
    """
    with MemoryFile(geotiff_bytes) as memfile:
        with memfile.open() as src:
            if src.crs is None:
                raise ValueError("GeoTIFF has no CRS defined")
            crs_str = src.crs.to_string()
            nodata = src.nodata

            if boundary_geojson is not None:
                geom = [mapping(shape(boundary_geojson))]
                clipped, out_transform = rasterio_mask(src, geom, crop=True, filled=False)
                red = clipped[red_band_index - 1].filled(np.nan)
                nir = clipped[nir_band_index - 1].filled(np.nan)
                scl = clipped[scl_band_index - 1].filled(0) if (scl_band_index and src.count >= scl_band_index) else None
                profile = src.profile.copy()
                profile.update(height=red.shape[0], width=red.shape[1], transform=out_transform)
            else:
                red = src.read(red_band_index).astype(np.float64)
                nir = src.read(nir_band_index).astype(np.float64)
                scl = src.read(scl_band_index) if (scl_band_index and src.count >= scl_band_index) else None
                profile = src.profile.copy()

            stats = compute_ndvi_stats(red, nir, scl_band=scl, nodata_value=nodata)
            stats["crs"] = crs_str
            stats["source_width"] = src.width
            stats["source_height"] = src.height
            stats["source_bands"] = src.count

            # Write output NDVI GeoTIFF
            denom = nir.astype(np.float64) + red.astype(np.float64)
            ndvi_arr = np.where(denom != 0, (nir - red) / denom, -9999.0).astype(np.float32)
            profile.update(dtype="float32", count=1, nodata=-9999.0)
            with MemoryFile() as out_mem:
                with out_mem.open(**profile) as dst:
                    dst.write(ndvi_arr, 1)
                stats["output_geotiff_bytes_len"] = len(out_mem.read())

            return stats


def compute_ndvi_stats(
    red_band: np.ndarray,
    nir_band: np.ndarray,
    scl_band: Optional[np.ndarray] = None,
    nodata_value: Optional[float] = None,
    boundary_geojson: Optional[Dict[str, Any]] = None,
    bbox: Optional[List[float]] = None,
) -> Dict[str, Any]:
    if red_band.shape != nir_band.shape:
        raise ValueError(f"Band shape mismatch: red={red_band.shape}, nir={nir_band.shape}")

    red = red_band.astype(np.float64)
    nir = nir_band.astype(np.float64)

    valid_mask = ~(np.isnan(red) | np.isnan(nir))
    if nodata_value is not None and not np.isnan(nodata_value):
        valid_mask &= (red != nodata_value) & (nir != nodata_value)

    if scl_band is not None:
        if scl_band.shape != red.shape:
            raise ValueError("SCL band shape mismatch")
        cloud_classes = np.isin(scl_band, [0, 1, 3, 8, 9, 10])
        valid_mask &= ~cloud_classes

    if boundary_geojson is not None and bbox is not None and len(bbox) == 4:
        poly = shape(boundary_geojson)
        rows, cols = red.shape
        minx, miny, maxx, maxy = bbox
        xs = np.linspace(minx, maxx, cols)
        ys = np.linspace(maxy, miny, rows)
        clip_mask = np.zeros((rows, cols), dtype=bool)
        for r in range(rows):
            for c in range(cols):
                if poly.contains(Point(float(xs[c]), float(ys[r]))):
                    clip_mask[r, c] = True
        valid_mask &= clip_mask

    denom = nir + red
    valid_mask &= (denom != 0)
    if not np.any(valid_mask):
        raise ValueError("No valid unmasked pixels remain inside boundary")

    ndvi = np.zeros_like(red, dtype=np.float64)
    ndvi[valid_mask] = (nir[valid_mask] - red[valid_mask]) / denom[valid_mask]
    vals = ndvi[valid_mask]

    return {
        "valid_pixel_count": int(np.sum(valid_mask)),
        "total_pixel_count": int(red.size),
        "valid_coverage_pct": round(float(np.sum(valid_mask) * 100.0 / red.size), 2),
        "ndvi_mean": round(float(np.mean(vals)), 4),
        "ndvi_min": round(float(np.min(vals)), 4),
        "ndvi_max": round(float(np.max(vals)), 4),
        "vegetation_coverage_pct": round(float(np.mean(vals >= 0.2) * 100.0), 2),
        "water_coverage_pct": round(float(np.mean(vals < 0.0) * 100.0), 2),
        "vegetation_density": {
            "dense_canopy_pct": round(float(np.mean(vals >= 0.6) * 100.0), 2),
            "moderate_canopy_pct": round(float(np.mean((vals >= 0.4) & (vals < 0.6)) * 100.0), 2),
            "sparse_vegetation_pct": round(float(np.mean((vals >= 0.2) & (vals < 0.4)) * 100.0), 2),
            "non_vegetated_pct": round(float(np.mean(vals < 0.2) * 100.0), 2),
        },
        "formula": "(B08 - B04) / (B08 + B04)",
    }


def _extract_band_arrays(
    geotiff_bytes: bytes,
    red_band_index: int,
    nir_band_index: int,
    scl_band_index: Optional[int],
    green_band_index: Optional[int],
    boundary_geojson: Optional[Dict[str, Any]],
) -> Dict[str, Any]:
    with MemoryFile(geotiff_bytes) as memfile:
        with memfile.open() as src:
            if src.crs is None:
                raise ValueError("GeoTIFF has no CRS defined")
            crs_str = src.crs.to_string()
            nodata = src.nodata
            if boundary_geojson is not None:
                geom = [mapping(shape(boundary_geojson))]
                clipped, out_transform = rasterio_mask(src, geom, crop=True, filled=False)
                red = clipped[red_band_index - 1].filled(np.nan).astype(np.float64)
                nir = clipped[nir_band_index - 1].filled(np.nan).astype(np.float64)
                scl = clipped[scl_band_index - 1].filled(0) if (scl_band_index and src.count >= scl_band_index) else None
                green = clipped[green_band_index - 1].filled(np.nan).astype(np.float64) if (green_band_index and src.count >= green_band_index) else None
                profile = src.profile.copy()
                profile.update(height=red.shape[0], width=red.shape[1], transform=out_transform)
            else:
                red = src.read(red_band_index).astype(np.float64)
                nir = src.read(nir_band_index).astype(np.float64)
                scl = src.read(scl_band_index) if (scl_band_index and src.count >= scl_band_index) else None
                green = src.read(green_band_index).astype(np.float64) if (green_band_index and src.count >= green_band_index) else None
                profile = src.profile.copy()
            return {
                "red": red,
                "nir": nir,
                "scl": scl,
                "green": green,
                "nodata": nodata,
                "crs": crs_str,
                "is_geographic": src.crs.is_geographic,
                "transform": profile["transform"],
                "profile": profile,
            }


def _compute_ndvi_matrix(
    red: np.ndarray,
    nir: np.ndarray,
    scl: Optional[np.ndarray],
    nodata: Optional[float],
) -> tuple[np.ndarray, np.ndarray]:
    valid = ~(np.isnan(red) | np.isnan(nir))
    if nodata is not None and not np.isnan(nodata):
        valid &= (red != nodata) & (nir != nodata)
    if scl is not None:
        cloud_classes = np.isin(scl, [0, 1, 3, 8, 9, 10])
        valid &= ~cloud_classes
    denom = nir + red
    valid &= (denom != 0)
    ndvi = np.full(red.shape, np.nan, dtype=np.float64)
    ndvi[valid] = (nir[valid] - red[valid]) / denom[valid]
    return ndvi, valid


def _estimate_pixel_area_ha(transform: Any, is_geographic: bool, center_lat: float) -> float:
    px_w = abs(float(transform.a))
    px_h = abs(float(transform.e))
    if is_geographic:
        meters_per_deg_lat = 111320.0
        meters_per_deg_lon = 111320.0 * max(0.1, float(np.cos(np.radians(center_lat))))
        area_m2 = (px_w * meters_per_deg_lon) * (px_h * meters_per_deg_lat)
    else:
        area_m2 = px_w * px_h
    return area_m2 / 10000.0


def compute_change_detection(
    baseline_bytes: bytes,
    current_bytes: bytes,
    decline_threshold: float = -0.15,
    gain_threshold: float = 0.15,
    red_band_index: int = 1,
    nir_band_index: int = 2,
    scl_band_index: Optional[int] = 3,
    green_band_index: Optional[int] = 4,
    boundary_geojson: Optional[Dict[str, Any]] = None,
) -> Dict[str, Any]:
    """
    Deterministic Phase 5 Environmental Change Detection processor.
    Compares a baseline GeoTIFF against a current GeoTIFF within an optional boundary.
    """
    import base64
    from rasterio.features import shapes as rasterio_shapes

    base = _extract_band_arrays(
        baseline_bytes, red_band_index, nir_band_index, scl_band_index, green_band_index, boundary_geojson
    )
    curr = _extract_band_arrays(
        current_bytes, red_band_index, nir_band_index, scl_band_index, green_band_index, boundary_geojson
    )

    if base["crs"] != curr["crs"]:
        raise ValueError(f"CRS mismatch between baseline ({base['crs']}) and current ({curr['crs']})")
    if base["red"].shape != curr["red"].shape:
        raise ValueError(
            f"Raster dimension mismatch after clipping: baseline={base['red'].shape}, current={curr['red'].shape}"
        )

    base_ndvi, base_valid = _compute_ndvi_matrix(base["red"], base["nir"], base["scl"], base["nodata"])
    curr_ndvi, curr_valid = _compute_ndvi_matrix(curr["red"], curr["nir"], curr["scl"], curr["nodata"])

    joint_valid = base_valid & curr_valid
    total_pixels = int(joint_valid.size)
    valid_pixels = int(np.sum(joint_valid))
    if valid_pixels == 0:
        raise ValueError("No overlapping valid unmasked pixels between baseline and current observations")

    valid_coverage_pct = round(float(valid_pixels * 100.0 / total_pixels), 2)
    b_vals = base_ndvi[joint_valid]
    c_vals = curr_ndvi[joint_valid]
    delta_matrix = np.full(base_ndvi.shape, -9999.0, dtype=np.float32)
    delta_vals = c_vals - b_vals
    delta_matrix[joint_valid] = delta_vals.astype(np.float32)

    decline_mask = joint_valid & ((curr_ndvi - base_ndvi) <= decline_threshold)
    gain_mask = joint_valid & ((curr_ndvi - base_ndvi) >= gain_threshold)
    stable_mask = joint_valid & (~decline_mask) & (~gain_mask)

    decline_count = int(np.sum(decline_mask))
    gain_count = int(np.sum(gain_mask))
    stable_count = int(np.sum(stable_mask))

    rows, cols = base_ndvi.shape
    center_lat = float(base["transform"].f + (rows / 2.0) * base["transform"].e)
    pixel_area_ha = _estimate_pixel_area_ha(base["transform"], base["is_geographic"], center_lat)

    decline_pct = round(float(decline_count * 100.0 / valid_pixels), 2)
    gain_pct = round(float(gain_count * 100.0 / valid_pixels), 2)
    stable_pct = round(float(stable_count * 100.0 / valid_pixels), 2)

    # Optional NDWI water extent comparison when Green band is present in both
    water_metrics: Optional[Dict[str, Any]] = None
    if base["green"] is not None and curr["green"] is not None:
        b_ndwi_denom = base["green"] + base["nir"]
        c_ndwi_denom = curr["green"] + curr["nir"]
        w_valid = joint_valid & (b_ndwi_denom != 0) & (c_ndwi_denom != 0)
        if np.any(w_valid):
            b_ndwi = (base["green"][w_valid] - base["nir"][w_valid]) / b_ndwi_denom[w_valid]
            c_ndwi = (curr["green"][w_valid] - curr["nir"][w_valid]) / c_ndwi_denom[w_valid]
            b_water_pct = round(float(np.mean(b_ndwi > 0.0) * 100.0), 2)
            c_water_pct = round(float(np.mean(c_ndwi > 0.0) * 100.0), 2)
            water_metrics = {
                "baseline_water_pct": b_water_pct,
                "current_water_pct": c_water_pct,
                "water_extent_delta_pct": round(c_water_pct - b_water_pct, 2),
                "formula": "(GREEN - NIR) / (GREEN + NIR)",
            }

    # Extract vector change-zone polygons (1 = DECLINE, 2 = GAIN)
    zone_labels = np.zeros(base_ndvi.shape, dtype=np.uint8)
    zone_labels[decline_mask] = 1
    zone_labels[gain_mask] = 2
    change_zones: List[Dict[str, Any]] = []
    for geom_dict, val in rasterio_shapes(zone_labels, mask=(zone_labels > 0), transform=base["transform"]):
        label = int(val)
        zone_type = "OBSERVED_VEGETATION_DECLINE" if label == 1 else "VEGETATION_IMPROVEMENT"
        poly = shape(geom_dict)
        if poly.is_empty:
            continue
        zone_mask = decline_mask if label == 1 else gain_mask
        mean_delta = float(np.mean((curr_ndvi - base_ndvi)[zone_mask]))
        area_ha = round(float(poly.area * (111.32 ** 2) * 100.0 if base["is_geographic"] else poly.area / 10000.0), 4)
        change_zones.append({
            "zone_type": zone_type,
            "severity": "HIGH" if (label == 1 and mean_delta <= -0.30) else ("MODERATE" if label == 1 else "POSITIVE"),
            "mean_ndvi_delta": round(mean_delta, 4),
            "estimated_area_ha": area_ha,
            "geometry": geom_dict,
        })

    # Write change-detection NDVI delta GeoTIFF
    out_profile = base["profile"].copy()
    out_profile.update(dtype="float32", count=1, nodata=-9999.0)
    with MemoryFile() as out_mem:
        with out_mem.open(**out_profile) as dst:
            dst.write(delta_matrix, 1)
        out_b64 = base64.b64encode(out_mem.read()).decode("ascii")

    if valid_coverage_pct >= 80.0:
        evidence_quality = "HIGH"
    elif valid_coverage_pct >= 50.0:
        evidence_quality = "MEDIUM"
    elif valid_coverage_pct >= 20.0:
        evidence_quality = "LOW"
    else:
        evidence_quality = "INSUFFICIENT_DATA"

    mean_delta_val = round(float(np.mean(delta_vals)), 4)
    return {
        "crs": base["crs"],
        "valid_pixel_count": valid_pixels,
        "total_pixel_count": total_pixels,
        "valid_coverage_pct": valid_coverage_pct,
        "evidence_quality": evidence_quality,
        "baseline_ndvi_mean": round(float(np.mean(b_vals)), 4),
        "baseline_ndvi_median": round(float(np.median(b_vals)), 4),
        "baseline_ndvi_min": round(float(np.min(b_vals)), 4),
        "baseline_ndvi_max": round(float(np.max(b_vals)), 4),
        "baseline_ndvi_std": round(float(np.std(b_vals)), 4),
        "current_ndvi_mean": round(float(np.mean(c_vals)), 4),
        "current_ndvi_median": round(float(np.median(c_vals)), 4),
        "current_ndvi_min": round(float(np.min(c_vals)), 4),
        "current_ndvi_max": round(float(np.max(c_vals)), 4),
        "current_ndvi_std": round(float(np.std(c_vals)), 4),
        "ndvi_delta_mean": mean_delta_val,
        "ndvi_delta_median": round(float(np.median(delta_vals)), 4),
        "decline_threshold": decline_threshold,
        "gain_threshold": gain_threshold,
        "decline_pixel_count": decline_count,
        "gain_pixel_count": gain_count,
        "stable_pixel_count": stable_count,
        "decline_pct": decline_pct,
        "gain_pct": gain_pct,
        "stable_pct": stable_pct,
        "estimated_decline_area_ha": round(decline_count * pixel_area_ha, 4),
        "estimated_gain_area_ha": round(gain_count * pixel_area_ha, 4),
        "estimated_stable_area_ha": round(stable_count * pixel_area_ha, 4),
        "water_metrics": water_metrics,
        "change_zones": change_zones[:200],
        "formula": "NDVI = (NIR - RED) / (NIR + RED); Delta = NDVI_current - NDVI_baseline",
        "output_change_geotiff_b64": out_b64,
    }
