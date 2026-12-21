from typing import Any, Dict, List, Optional
from shapely.geometry import mapping, shape
from shapely.ops import unary_union
from shapely.validation import make_valid

from tree_intelligence.image_coregistration import transform_crowns_to_reference
from tree_intelligence.image_validator import (
    DEFAULT_MIN_COMPARISON_COVERAGE_PCT,
    compute_valid_comparison_footprint,
    reproject_geom,
    select_local_utm_crs,
)


def _is_inside_valid_zone(geom: Any, valid_zone: Any, min_overlap_ratio: float = 0.5) -> bool:
    if valid_zone is None:
        return True
    if not valid_zone.intersects(geom):
        return False
    g_area = float(geom.area)
    if g_area <= 0.0:
        return valid_zone.contains(geom)
    inter_area = float(valid_zone.intersection(geom).area)
    return (inter_area / g_area) >= min_overlap_ratio


def match_temporal_crowns(
    historical_crowns: List[Dict[str, Any]],
    current_crowns: List[Dict[str, Any]],
    project_boundary_geojson: Optional[Dict[str, Any]] = None,
    max_centroid_dist_m: float = 3.5,
    min_match_score: float = 0.45,
    baseline_valid_footprint_geojson: Optional[Dict[str, Any]] = None,
    current_valid_footprint_geojson: Optional[Dict[str, Any]] = None,
    baseline_cloud_mask_geojson: Optional[Dict[str, Any]] = None,
    current_cloud_mask_geojson: Optional[Dict[str, Any]] = None,
    min_coverage_pct: float = DEFAULT_MIN_COMPARISON_COVERAGE_PCT,
    registration_result: Optional[Dict[str, Any]] = None,
) -> Dict[str, Any]:
    """
    1-to-1 spatial matching between historical baseline crowns and post-completion crowns
    within the co-registered, NoData-excluded valid comparison footprint.
    """
    if registration_result is not None:
        if registration_result.get("processing_status") == "REGISTRATION_FAILED":
            return {
                "comparison_status": "REGISTRATION_FAILED",
                "reason": registration_result.get("reason", "Image co-registration failed quality requirements."),
                "registration": registration_result,
                "coverage": None,
                "summary": {
                    "comparison_status": "REGISTRATION_FAILED",
                    "historical_detected_crown_count": len(historical_crowns),
                    "post_completion_detected_crown_count": len(current_crowns),
                    "persistent_crown_count": 0,
                    "potential_loss_count": 0,
                    "potential_new_growth_count": 0,
                    "outside_valid_comparison_count": 0,
                },
                "matches": [],
                "historical_classifications": [],
                "current_classifications": [],
                "anomalies": [],
            }
        if registration_result.get("processing_status") == "REGISTERED":
            current_crowns = transform_crowns_to_reference(current_crowns, registration_result)

    coverage = compute_valid_comparison_footprint(
        baseline_valid_geojson=baseline_valid_footprint_geojson,
        current_valid_geojson=current_valid_footprint_geojson,
        project_boundary_geojson=project_boundary_geojson,
        baseline_cloud_mask_geojson=baseline_cloud_mask_geojson,
        current_cloud_mask_geojson=current_cloud_mask_geojson,
        min_coverage_pct=min_coverage_pct,
    )

    if coverage["status"] == "INSUFFICIENT_EVIDENCE":
        return {
            "comparison_status": "INSUFFICIENT_EVIDENCE",
            "reason": (
                f"Valid comparison coverage ({coverage['valid_coverage_pct']}%) is below "
                f"minimum threshold ({min_coverage_pct}%)."
            ),
            "registration": registration_result,
            "coverage": coverage,
            "summary": {
                "comparison_status": "INSUFFICIENT_EVIDENCE",
                "historical_detected_crown_count": len(historical_crowns),
                "post_completion_detected_crown_count": len(current_crowns),
                "persistent_crown_count": 0,
                "potential_loss_count": 0,
                "potential_new_growth_count": 0,
                "outside_valid_comparison_count": len(historical_crowns) + len(current_crowns),
                "valid_coverage_pct": coverage["valid_coverage_pct"],
                "valid_comparison_area_sqm": coverage["valid_comparison_area_sqm"],
                "excluded_area_sqm": coverage["excluded_area_sqm"],
            },
            "matches": [],
            "historical_classifications": [{**c, "temporal_status": "OUTSIDE_VALID_COMPARISON"} for c in historical_crowns],
            "current_classifications": [{**c, "temporal_status": "OUTSIDE_VALID_COMPARISON"} for c in current_crowns],
            "anomalies": [],
        }

    valid_fp_geojson = coverage.get("valid_comparison_footprint_4326")
    valid_zone = shape(valid_fp_geojson) if valid_fp_geojson else (
        shape(project_boundary_geojson) if project_boundary_geojson else None
    )
    if valid_zone is not None and not valid_zone.is_valid:
        valid_zone = make_valid(valid_zone)

    boundary_only = shape(project_boundary_geojson) if project_boundary_geojson else None
    if boundary_only is not None and not boundary_only.is_valid:
        boundary_only = make_valid(boundary_only)

    hist_geoms = [shape(c["crown_geometry"]) for c in historical_crowns]
    curr_geoms = [shape(c["crown_geometry"]) for c in current_crowns]

    # Select local UTM projected CRS for metric distances & IoU
    ref_geom = valid_zone or (hist_geoms[0] if hist_geoms else (curr_geoms[0] if curr_geoms else None))
    utm_crs = select_local_utm_crs(ref_geom) if ref_geom is not None else "EPSG:3857"
    hist_geoms_m = [reproject_geom(g, "EPSG:4326", utm_crs) for g in hist_geoms]
    curr_geoms_m = [reproject_geom(g, "EPSG:4326", utm_crs) for g in curr_geoms]

    candidates = []
    for hi, hc in enumerate(historical_crowns):
        hg = hist_geoms[hi]
        if not _is_inside_valid_zone(hg, valid_zone):
            continue
        hg_m = hist_geoms_m[hi]
        for ci, cc in enumerate(current_crowns):
            cg = curr_geoms[ci]
            if not _is_inside_valid_zone(cg, valid_zone):
                continue
            cg_m = curr_geoms_m[ci]
            dist_m = round(float(hg_m.centroid.distance(cg_m.centroid)), 3)
            if dist_m > max_centroid_dist_m and not hg_m.intersects(cg_m):
                continue
            inter_area = hg_m.intersection(cg_m).area
            union_area = hg_m.union(cg_m).area
            iou = (inter_area / union_area) if union_area > 0 else 0.0
            area_a = max(1e-6, float(hc.get("crown_area_sqm", hg_m.area or 1.0)))
            area_b = max(1e-6, float(cc.get("crown_area_sqm", cg_m.area or 1.0)))
            area_sim = min(area_a, area_b) / max(area_a, area_b)
            dist_score = max(0.0, 1.0 - (dist_m / max(1e-6, max_centroid_dist_m)))
            score = round(0.50 * iou + 0.30 * dist_score + 0.20 * area_sim, 4)
            candidates.append((score, hi, ci, dist_m, round(iou, 4)))

    candidates.sort(key=lambda x: -x[0])
    matched_h = set()
    matched_c = set()
    matches: List[Dict[str, Any]] = []

    for score, hi, ci, dist_m, iou in candidates:
        if hi in matched_h or ci in matched_c:
            continue
        if score >= min_match_score:
            matched_h.add(hi)
            matched_c.add(ci)
            matches.append({
                "historical_detection_id": historical_crowns[hi].get("id") or historical_crowns[hi].get("detection_id"),
                "current_detection_id": current_crowns[ci].get("id") or current_crowns[ci].get("detection_id"),
                "matching_score": score,
                "centroid_distance_m": dist_m,
                "overlap_score": iou,
                "historical_status": "PERSISTENT",
                "current_status": "EXISTING_CROWN",
            })

    hist_statuses: List[Dict[str, Any]] = []
    loss_geoms = []
    ambig_hist_count = 0
    loss_count = 0
    outside_count = 0

    for hi, hc in enumerate(historical_crowns):
        hg = hist_geoms[hi]
        if not _is_inside_valid_zone(hg, valid_zone):
            outside_count += 1
            hist_statuses.append({**hc, "temporal_status": "OUTSIDE_VALID_COMPARISON"})
            continue
        if hi in matched_h:
            hist_statuses.append({**hc, "temporal_status": "PERSISTENT"})
        elif float(hc.get("confidence", 1.0)) < 0.50:
            ambig_hist_count += 1
            hist_statuses.append({**hc, "temporal_status": "AMBIGUOUS"})
        else:
            loss_count += 1
            loss_geoms.append(hg)
            hist_statuses.append({**hc, "temporal_status": "POTENTIAL_LOSS"})

    curr_statuses: List[Dict[str, Any]] = []
    gain_geoms = []
    outside_boundary_curr_geoms = []
    new_growth_count = 0
    ambig_new_count = 0

    for ci, cc in enumerate(current_crowns):
        cg = curr_geoms[ci]
        if not _is_inside_valid_zone(cg, valid_zone):
            outside_count += 1
            if boundary_only is not None and not boundary_only.intersects(cg):
                outside_boundary_curr_geoms.append(cg)
            curr_statuses.append({**cc, "temporal_status": "OUTSIDE_VALID_COMPARISON"})
            continue
        if ci in matched_c:
            curr_statuses.append({**cc, "temporal_status": "EXISTING_CROWN"})
        elif float(cc.get("confidence", 1.0)) < 0.50:
            ambig_new_count += 1
            curr_statuses.append({**cc, "temporal_status": "AMBIGUOUS_NEW_DETECTION"})
        else:
            new_growth_count += 1
            gain_geoms.append(cg)
            curr_statuses.append({**cc, "temporal_status": "POTENTIAL_NEW_GROWTH"})

    hist_count = len(historical_crowns)
    curr_count = len(current_crowns)
    hist_area = round(sum(float(c.get("crown_area_sqm", 0.0)) for c in historical_crowns), 4)
    curr_area = round(sum(float(c.get("crown_area_sqm", 0.0)) for c in current_crowns), 4)

    loss_rate = round((loss_count * 100.0 / hist_count), 2) if hist_count > 0 else 0.0
    gain_rate = round((new_growth_count * 100.0 / hist_count), 2) if hist_count > 0 else 0.0
    area_pct = round(((curr_area - hist_area) * 100.0 / hist_area), 2) if hist_area > 0 else 0.0

    anomalies: List[Dict[str, Any]] = []
    if loss_geoms:
        merged_loss = unary_union([g.buffer(0.00002) for g in loss_geoms])
        sev = "CRITICAL" if loss_count >= 10 else ("HIGH" if loss_count >= 3 else "MEDIUM")
        anomalies.append({
            "anomaly_type": "POTENTIAL_TREE_LOSS_CLUSTER",
            "severity": sev,
            "confidence": 0.70,
            "change_geometry": mapping(merged_loss),
            "affected_count": loss_count,
        })
    if gain_geoms:
        merged_gain = unary_union([g.buffer(0.00002) for g in gain_geoms])
        anomalies.append({
            "anomaly_type": "POTENTIAL_NEW_GROWTH_CLUSTER",
            "severity": "LOW",
            "confidence": 0.65,
            "change_geometry": mapping(merged_gain),
            "affected_count": new_growth_count,
        })
    if outside_boundary_curr_geoms:
        merged_out = unary_union(outside_boundary_curr_geoms)
        anomalies.append({
            "anomaly_type": "OUTSIDE_APPROVED_BOUNDARY_CHANGE",
            "severity": "HIGH",
            "confidence": 0.80,
            "change_geometry": mapping(merged_out),
            "affected_count": len(outside_boundary_curr_geoms),
        })

    return {
        "comparison_status": "COMPLETED",
        "registration": registration_result,
        "coverage": coverage,
        "summary": {
            "comparison_status": "COMPLETED",
            "metric_crs": utm_crs,
            "max_centroid_dist_m": max_centroid_dist_m,
            "historical_detected_crown_count": hist_count,
            "post_completion_detected_crown_count": curr_count,
            "persistent_crown_count": len(matches),
            "potential_loss_count": loss_count,
            "potential_new_growth_count": new_growth_count,
            "ambiguous_historical_crown_count": ambig_hist_count,
            "ambiguous_new_detections": ambig_new_count,
            "outside_valid_comparison_count": outside_count,
            "valid_coverage_pct": coverage.get("valid_coverage_pct"),
            "valid_comparison_area_sqm": coverage.get("valid_comparison_area_sqm"),
            "excluded_area_sqm": coverage.get("excluded_area_sqm"),
            "historical_crown_covered_area_sqm": hist_area,
            "post_completion_crown_covered_area_sqm": curr_area,
            "net_crown_count_difference": curr_count - hist_count,
            "net_crown_covered_area_difference_sqm": round(curr_area - hist_area, 4),
            "potential_crown_loss_rate_pct": loss_rate,
            "potential_crown_gain_rate_pct": gain_rate,
            "area_percentage_change": area_pct,
            "estimation_caveat": "Detection-derived estimates from crown matching within valid co-registered footprint; not independently verified tree planting or removal counts.",
        },
        "matches": matches,
        "historical_classifications": hist_statuses,
        "current_classifications": curr_statuses,
        "anomalies": anomalies,
    }
