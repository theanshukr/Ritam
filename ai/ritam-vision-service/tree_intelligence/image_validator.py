import math
from typing import Any, Dict, List, Optional
import numpy as np
from pyproj import CRS, Geod, Transformer
from rasterio.features import shapes
from rasterio.io import MemoryFile
from shapely import transform as shapely_vec_transform
from shapely.geometry import MultiPolygon, Polygon, box, mapping, shape
from shapely.ops import unary_union
from shapely.validation import make_valid

DEFAULT_MAX_DETECTREE2_GSD_M = 0.25  # 25 cm/px configurable upper bound for individual crown delineation
DEFAULT_MAX_NODATA_PCT = 40.0
DEFAULT_MIN_COMPARISON_COVERAGE_PCT = 20.0
GEOD_WGS84 = Geod(ellps="WGS84")


def select_local_utm_crs(geom_4326: Any) -> str:
    """Selects an appropriate WGS84 UTM projected CRS for local metric area/distance calculations."""
    c = geom_4326.centroid
    lon = max(-180.0, min(180.0, float(c.x)))
    lat = max(-80.0, min(84.0, float(c.y)))
    zone = min(60, max(1, int((lon + 180.0) // 6.0) + 1))
    epsg = (32600 + zone) if lat >= 0 else (32700 + zone)
    return f"EPSG:{epsg}"


def reproject_geom(geom: Any, src_crs: str, dst_crs: str) -> Any:
    """Reprojects a Shapely geometry cleanly without deprecation warnings."""
    if geom is None or geom.is_empty or src_crs.upper() == dst_crs.upper():
        return geom
    tr = Transformer.from_crs(src_crs, dst_crs, always_xy=True)

    def _fn(coords: np.ndarray) -> np.ndarray:
        if len(coords) == 0:
            return coords
        xs, ys = tr.transform(coords[:, 0], coords[:, 1])
        return np.column_stack([xs, ys])

    out = shapely_vec_transform(geom, _fn)
    if not out.is_valid:
        out = make_valid(out)
    return out


def compute_metric_area_sqm(geom_4326: Any) -> float:
    """Computes polygon area in m^2 using local UTM projected CRS (with geodesic fallback)."""
    if geom_4326 is None or geom_4326.is_empty:
        return 0.0
    try:
        utm_crs = select_local_utm_crs(geom_4326)
        proj = reproject_geom(geom_4326, "EPSG:4326", utm_crs)
        return round(abs(float(proj.area)), 4)
    except Exception:
        area, _ = GEOD_WGS84.geometry_area_perimeter(geom_4326)
        return round(abs(float(area)), 4)


def _estimate_gsd_meters(crs_str: str, transform: Any, width: int, height: int) -> float:
    px_x = abs(float(transform.a))
    px_y = abs(float(transform.e))
    crs_obj = CRS.from_user_input(crs_str)
    if crs_obj.is_projected:
        return round((px_x + px_y) / 2.0, 4)
    center_lat = float(transform.f) + (height / 2.0) * float(transform.e)
    m_per_deg_lat = 111_320.0
    m_per_deg_lon = 111_320.0 * max(0.1, math.cos(math.radians(center_lat)))
    return round(((px_x * m_per_deg_lon) + (px_y * m_per_deg_lat)) / 2.0, 4)


def _extract_valid_pixel_mask(src: Any, external_cloud_mask: Optional[np.ndarray] = None) -> np.ndarray:
    """
    Computes a 2D boolean mask of valid pixels respecting:
    - Rasterio dataset mask (internal/sidecar .msk + alpha/nodata)
    - Per-band nodata values and floating-point NaNs
    - Optional external cloud/shadow mask (True = valid, False = masked/cloud)
    """
    valid = src.dataset_mask() > 0
    nodatavals = src.nodatavals
    for b_idx in range(1, src.count + 1):
        band = src.read(b_idx)
        nd = nodatavals[b_idx - 1] if nodatavals and b_idx - 1 < len(nodatavals) else src.nodata
        if nd is not None:
            if isinstance(nd, float) and math.isnan(nd):
                valid &= ~np.isnan(band)
            else:
                valid &= (band != nd)
        if np.issubdtype(band.dtype, np.floating):
            valid &= np.isfinite(band)

    if external_cloud_mask is not None and external_cloud_mask.shape == valid.shape:
        valid &= external_cloud_mask.astype(bool)
    return valid


def _mask_to_4326_polygon(valid_mask: np.ndarray, transform: Any, crs_str: str) -> Optional[Any]:
    polys: List[Polygon] = []
    for geom_dict, val in shapes(valid_mask.astype(np.uint8), mask=valid_mask, transform=transform):
        if int(val) != 1:
            continue
        g = shape(geom_dict)
        if not g.is_valid:
            g = make_valid(g)
        if g.is_empty:
            continue
        if isinstance(g, Polygon):
            polys.append(g)
        elif isinstance(g, MultiPolygon):
            polys.extend([p for p in g.geoms if not p.is_empty])

    if not polys:
        return None
    merged = unary_union(polys)
    if not merged.is_valid:
        merged = make_valid(merged)
    if merged.is_empty:
        return None
    return reproject_geom(merged, crs_str, "EPSG:4326")


def validate_imagery_bytes(
    raw_bytes: bytes,
    max_detectree2_gsd_m: float = DEFAULT_MAX_DETECTREE2_GSD_M,
    max_nodata_pct: float = DEFAULT_MAX_NODATA_PCT,
    external_cloud_mask: Optional[np.ndarray] = None,
) -> Dict[str, Any]:
    if not raw_bytes:
        return {
            "eligible_for_detectree2": False,
            "routing_target": "REJECTED",
            "quality_status": "INSUFFICIENT_IMAGE_QUALITY",
            "reason": "Uploaded imagery file is empty.",
        }

    try:
        with MemoryFile(raw_bytes) as mem:
            with mem.open() as src:
                if src.crs is None or src.transform is None:
                    return {
                        "eligible_for_detectree2": False,
                        "routing_target": "REJECTED",
                        "quality_status": "INVALID_GEOREFERENCING",
                        "reason": "Raster lacks CRS or affine geotransform; cannot perform georeferenced crown verification.",
                    }

                crs_str = src.crs.to_string()
                width, height, bands = int(src.width), int(src.height), int(src.count)
                if width < 32 or height < 32 or bands < 3:
                    return {
                        "eligible_for_detectree2": False,
                        "routing_target": "REJECTED",
                        "quality_status": "INSUFFICIENT_IMAGE_QUALITY",
                        "reason": f"Image dimensions ({width}x{height}, bands={bands}) insufficient for crown RGB segmentation.",
                    }

                gsd_m = _estimate_gsd_meters(crs_str, src.transform, width, height)
                valid_mask = _extract_valid_pixel_mask(src, external_cloud_mask=external_cloud_mask)
                total_px = max(1, int(valid_mask.size))
                valid_px = int(np.sum(valid_mask))
                nodata_px = total_px - valid_px
                nodata_pct = round(nodata_px * 100.0 / total_px, 2)
                valid_coverage_pct = round(valid_px * 100.0 / total_px, 2)

                bounds = src.bounds
                bbox_poly = box(bounds.left, bounds.bottom, bounds.right, bounds.top)
                bbox_4326 = reproject_geom(bbox_poly, crs_str, "EPSG:4326")
                valid_geom_4326 = _mask_to_4326_polygon(valid_mask, src.transform, crs_str)
                excluded_geom_4326 = None
                if valid_geom_4326 is not None and not valid_geom_4326.is_empty:
                    diff = bbox_4326.difference(valid_geom_4326)
                    if diff is not None and not diff.is_empty:
                        excluded_geom_4326 = diff if diff.is_valid else make_valid(diff)
                else:
                    excluded_geom_4326 = bbox_4326

                valid_area_sqm = compute_metric_area_sqm(valid_geom_4326)
                excluded_area_sqm = compute_metric_area_sqm(excluded_geom_4326)

                common_geo = {
                    "gsd_m": gsd_m,
                    "crs": crs_str,
                    "width": width,
                    "height": height,
                    "bands": bands,
                    "nodata_pct": nodata_pct,
                    "valid_coverage_pct": valid_coverage_pct,
                    "valid_area_sqm": valid_area_sqm,
                    "excluded_area_sqm": excluded_area_sqm,
                    "transform": [float(x) for x in list(src.transform)[:6]],
                    "footprint_4326": mapping(bbox_4326),
                    "valid_footprint_4326": mapping(valid_geom_4326) if valid_geom_4326 is not None else None,
                    "excluded_nodata_footprint_4326": mapping(excluded_geom_4326) if excluded_geom_4326 is not None else None,
                }

                if nodata_pct > max_nodata_pct or valid_geom_4326 is None:
                    return {
                        "eligible_for_detectree2": False,
                        "routing_target": "REJECTED",
                        "quality_status": "INSUFFICIENT_IMAGE_QUALITY",
                        "reason": f"NoData/masked percentage ({nodata_pct}%) exceeds maximum allowed ({max_nodata_pct}%).",
                        **common_geo,
                    }

                if gsd_m >= 5.0:
                    pipeline = "LANDSAT_VEGETATION_PIPELINE" if gsd_m >= 20.0 else "SENTINEL2_VEGETATION_PIPELINE"
                    return {
                        "eligible_for_detectree2": False,
                        "routing_target": pipeline,
                        "quality_status": "UNSUPPORTED_RESOLUTION",
                        "reason": f"GSD {gsd_m} m/px is satellite-scale; route to {pipeline} (NDVI/EVI/NDMI), not individual crown counting.",
                        **common_geo,
                    }

                if gsd_m > max_detectree2_gsd_m:
                    return {
                        "eligible_for_detectree2": False,
                        "routing_target": "MANUAL_REVIEW_OR_HIGHER_RES_REQUIRED",
                        "quality_status": "UNSUPPORTED_RESOLUTION",
                        "reason": f"GSD {gsd_m} m/px exceeds Detectree2 max threshold ({max_detectree2_gsd_m} m/px).",
                        **common_geo,
                    }

                return {
                    "eligible_for_detectree2": True,
                    "routing_target": "DETECTREE2_CROWN_PIPELINE",
                    "quality_status": "ELIGIBLE",
                    "reason": f"High-resolution imagery ({gsd_m} m/px, {bands} bands, {nodata_pct}% nodata) eligible for Detectree2.",
                    **common_geo,
                }
    except Exception as exc:
        return {
            "eligible_for_detectree2": False,
            "routing_target": "REJECTED",
            "quality_status": "INSUFFICIENT_IMAGE_QUALITY",
            "reason": f"Corrupt or unreadable raster: {exc}",
        }


def compute_valid_comparison_footprint(
    baseline_valid_geojson: Optional[Dict[str, Any]],
    current_valid_geojson: Optional[Dict[str, Any]],
    project_boundary_geojson: Optional[Dict[str, Any]] = None,
    baseline_cloud_mask_geojson: Optional[Dict[str, Any]] = None,
    current_cloud_mask_geojson: Optional[Dict[str, Any]] = None,
    min_coverage_pct: float = DEFAULT_MIN_COMPARISON_COVERAGE_PCT,
) -> Dict[str, Any]:
    """
    Computes the valid temporal comparison footprint (baseline_valid ∩ current_valid - clouds),
    optionally clipped to the approved project boundary, and validates minimum coverage.
    """
    boundary = shape(project_boundary_geojson) if project_boundary_geojson else None
    if boundary is not None and not boundary.is_valid:
        boundary = make_valid(boundary)

    base_geom = shape(baseline_valid_geojson) if baseline_valid_geojson else None
    if base_geom is not None and not base_geom.is_valid:
        base_geom = make_valid(base_geom)

    curr_geom = shape(current_valid_geojson) if current_valid_geojson else None
    if curr_geom is not None and not curr_geom.is_valid:
        curr_geom = make_valid(curr_geom)

    # Subtract cloud/shadow masks if supplied
    if base_geom is not None and baseline_cloud_mask_geojson:
        bc = shape(baseline_cloud_mask_geojson)
        base_geom = base_geom.difference(bc if bc.is_valid else make_valid(bc))
    if curr_geom is not None and current_cloud_mask_geojson:
        cc = shape(current_cloud_mask_geojson)
        curr_geom = curr_geom.difference(cc if cc.is_valid else make_valid(cc))

    if base_geom is not None and curr_geom is not None:
        valid_inter = base_geom.intersection(curr_geom)
        reference_geom = boundary if boundary is not None else base_geom.union(curr_geom)
    elif boundary is not None:
        valid_inter = boundary
        reference_geom = boundary
    else:
        return {
            "status": "NO_BOUNDARY_OR_FOOTPRINT",
            "sufficient_evidence": True,
            "valid_comparison_footprint_4326": None,
            "excluded_geometry_4326": None,
            "valid_comparison_area_sqm": None,
            "reference_area_sqm": None,
            "valid_coverage_pct": 100.0,
        }

    if boundary is not None:
        valid_inter = valid_inter.intersection(boundary)

    if valid_inter is not None and not valid_inter.is_valid:
        valid_inter = make_valid(valid_inter)

    excluded = reference_geom.difference(valid_inter) if (valid_inter is not None and not valid_inter.is_empty) else reference_geom
    if excluded is not None and not excluded.is_valid:
        excluded = make_valid(excluded)

    valid_area_sqm = compute_metric_area_sqm(valid_inter)
    ref_area_sqm = compute_metric_area_sqm(reference_geom)
    excluded_area_sqm = compute_metric_area_sqm(excluded)
    coverage_pct = round((valid_area_sqm * 100.0 / ref_area_sqm), 2) if ref_area_sqm > 0 else 0.0

    sufficient = valid_area_sqm > 0.0 and coverage_pct >= min_coverage_pct
    return {
        "status": "VALID_COMPARISON_FOOTPRINT" if sufficient else "INSUFFICIENT_EVIDENCE",
        "sufficient_evidence": sufficient,
        "min_coverage_threshold_pct": min_coverage_pct,
        "valid_comparison_footprint_4326": mapping(valid_inter) if (valid_inter is not None and not valid_inter.is_empty) else None,
        "excluded_geometry_4326": mapping(excluded) if (excluded is not None and not excluded.is_empty) else None,
        "valid_comparison_area_sqm": valid_area_sqm,
        "reference_area_sqm": ref_area_sqm,
        "excluded_area_sqm": excluded_area_sqm,
        "valid_coverage_pct": coverage_pct,
    }


def check_dataset_comparability(
    baseline_meta: Dict[str, Any],
    post_meta: Dict[str, Any],
    max_gsd_ratio: float = 3.0,
    min_coverage_pct: float = DEFAULT_MIN_COMPARISON_COVERAGE_PCT,
) -> Dict[str, Any]:
    warnings = []
    if not baseline_meta.get("eligible_for_detectree2") or not post_meta.get("eligible_for_detectree2"):
        return {
            "comparable": False,
            "status": "INCOMPARABLE_IMAGERY",
            "reason": "One or both imagery datasets failed Detectree2 resolution/quality eligibility.",
            "warnings": warnings,
        }

    gsd_a = float(baseline_meta["gsd_m"])
    gsd_b = float(post_meta["gsd_m"])
    ratio = max(gsd_a, gsd_b) / max(1e-6, min(gsd_a, gsd_b))
    if ratio > max_gsd_ratio:
        return {
            "comparable": False,
            "status": "INCOMPARABLE_RESOLUTION",
            "reason": f"GSD ratio ({ratio:.2f}x: {gsd_a} m vs {gsd_b} m) exceeds {max_gsd_ratio}x limit.",
            "warnings": warnings,
        }

    base_fp = baseline_meta.get("valid_footprint_4326") or baseline_meta.get("footprint_4326")
    post_fp = post_meta.get("valid_footprint_4326") or post_meta.get("footprint_4326")
    fp_a = shape(base_fp)
    fp_b = shape(post_fp)
    if not fp_a.intersects(fp_b):
        return {
            "comparable": False,
            "status": "NO_SPATIAL_OVERLAP",
            "reason": "Baseline and post-completion valid footprints do not intersect.",
            "warnings": warnings,
        }

    inter_area = compute_metric_area_sqm(fp_a.intersection(fp_b))
    min_area = min(compute_metric_area_sqm(fp_a), compute_metric_area_sqm(fp_b))
    overlap_pct = round(inter_area * 100.0 / max(1e-6, min_area), 2)
    if overlap_pct < min_coverage_pct:
        return {
            "comparable": False,
            "status": "INSUFFICIENT_EVIDENCE",
            "reason": f"Valid spatial overlap ({overlap_pct}%) is below minimum required ({min_coverage_pct}%).",
            "overlap_pct": overlap_pct,
            "warnings": warnings,
        }
    if overlap_pct < 40.0:
        warnings.append(f"Moderate spatial overlap ({overlap_pct}%) between baseline and post-completion imagery.")

    return {
        "comparable": True,
        "status": "COMPARABLE",
        "overlap_pct": overlap_pct,
        "gsd_ratio": round(ratio, 2),
        "warnings": warnings,
    }
