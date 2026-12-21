import statistics
from typing import Any, Dict, List, Optional
import numpy as np
from pyproj import Geod
from rasterio.features import shapes
from shapely.geometry import MultiPolygon, Polygon, mapping, shape
from shapely.validation import make_valid

from tree_intelligence.image_validator import compute_metric_area_sqm, reproject_geom

GEOD_WGS84 = Geod(ellps="WGS84")


def _compute_geodesic_area_sqm(geom_4326: Any) -> float:
    return compute_metric_area_sqm(geom_4326)


def project_tile_detections_to_4326(
    tile_detections: List[Dict[str, Any]],
    tile_transform: Any,
    source_crs: str,
    x_off: int,
    y_off: int,
    min_mask_pixels: int = 12,
) -> Dict[str, Any]:
    """Converts tile-local binary masks into validated EPSG:4326 crown polygons and metric areas."""
    projected: List[Dict[str, Any]] = []
    rejected = 0

    for det in tile_detections:
        mask = det.get("mask")
        if mask is None or int(np.sum(mask)) < min_mask_pixels:
            rejected += 1
            continue

        polys: List[Polygon] = []
        for geom_dict, val in shapes(mask.astype(np.uint8), mask=mask.astype(bool), transform=tile_transform):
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
            rejected += 1
            continue

        merged = polys[0] if len(polys) == 1 else MultiPolygon(polys)
        if source_crs.upper() != "EPSG:4326":
            merged = reproject_geom(merged, source_crs, "EPSG:4326")
        if not merged.is_valid:
            merged = make_valid(merged)
        if merged.is_empty:
            rejected += 1
            continue

        area_sqm = _compute_geodesic_area_sqm(merged)
        c = merged.centroid
        bx1, by1, bx2, by2 = det["bbox_tile_xyxy"]
        projected.append({
            "label": "detected_tree_crown",
            "confidence": float(det["confidence"]),
            "bbox_global_xyxy": [round(bx1 + x_off, 2), round(by1 + y_off, 2), round(bx2 + x_off, 2), round(by2 + y_off, 2)],
            "crown_geometry": mapping(merged),
            "centroid_4326": [round(c.x, 7), round(c.y, 7)],
            "crown_area_sqm": area_sqm,
            "_shapely_geom": merged,
        })

    return {"crowns": projected, "rejected": rejected}


def deduplicate_cross_tile_crowns(
    crowns: List[Dict[str, Any]],
    iou_threshold: float = 0.45,
) -> Dict[str, Any]:
    """Resolves duplicate crown detections across overlapping tile borders by confidence + polygon IoU."""
    ordered = sorted(crowns, key=lambda c: (-c["confidence"], -c["crown_area_sqm"]))
    kept: List[Dict[str, Any]] = []
    rejected_dups = 0

    for cand in ordered:
        g_cand = cand["_shapely_geom"]
        is_dup = False
        for prev in kept:
            g_prev = prev["_shapely_geom"]
            if not g_prev.intersects(g_cand):
                continue
            inter = g_prev.intersection(g_cand).area
            union = g_prev.union(g_cand).area
            if union > 0 and (inter / union) >= iou_threshold:
                is_dup = True
                break
        if is_dup:
            rejected_dups += 1
        else:
            cand_out = {k: v for k, v in cand.items() if k != "_shapely_geom"}
            cand_out["detection_id"] = f"crown-{len(kept)}"
            kept.append({**cand_out, "_shapely_geom": g_cand})

    clean_list = [{k: v for k, v in c.items() if k != "_shapely_geom"} for c in kept]
    areas = [c["crown_area_sqm"] for c in clean_list]
    confs = [c["confidence"] for c in clean_list]
    return {
        "crowns": clean_list,
        "total_detected_crown_count": len(clean_list),
        "total_crown_covered_area_sqm": round(sum(areas), 4),
        "average_crown_area_sqm": round(statistics.mean(areas), 4) if areas else 0.0,
        "median_crown_area_sqm": round(statistics.median(areas), 4) if areas else 0.0,
        "confidence_distribution": {
            "min": round(min(confs), 4) if confs else None,
            "max": round(max(confs), 4) if confs else None,
            "mean": round(statistics.mean(confs), 4) if confs else None,
        },
        "rejected_detections": rejected_dups,
    }
