import math
from typing import Any, Dict, List, Optional, Tuple
import numpy as np
from rasterio.io import MemoryFile
from rasterio.transform import from_origin
from rasterio.warp import Resampling, reproject
from scipy.ndimage import gaussian_filter, maximum_filter, sobel
from shapely import transform as shapely_vec_transform
from shapely.geometry import box, mapping, shape
from shapely.validation import make_valid

from tree_intelligence.image_validator import (
    _estimate_gsd_meters,
    _extract_valid_pixel_mask,
    compute_metric_area_sqm,
    reproject_geom,
    select_local_utm_crs,
)


def _to_luminance(rgb: np.ndarray) -> np.ndarray:
    if rgb.shape[0] >= 3:
        return (0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2]).astype(np.float32)
    return rgb[0].astype(np.float32)


def _phase_correlation_shift(ref: np.ndarray, mov: np.ndarray, valid: np.ndarray) -> Tuple[float, float, float]:
    """Estimates global (dx_px, dy_px) to align moving -> ref via FFT phase correlation."""
    ref_z = np.where(valid, ref - np.mean(ref[valid]), 0.0)
    mov_z = np.where(valid, mov - np.mean(mov[valid]), 0.0)
    f_ref = np.fft.fft2(ref_z)
    f_mov = np.fft.fft2(mov_z)
    cross = f_ref * np.conj(f_mov)
    mag = np.abs(cross)
    cross_norm = np.where(mag > 1e-8, cross / mag, 0.0)
    corr = np.real(np.fft.ifft2(cross_norm))
    h, w = corr.shape
    peak_idx = int(np.argmax(corr))
    py, px = divmod(peak_idx, w)
    peak_val = float(corr[py, px])
    dy = float(py if py <= h // 2 else py - h)
    dx = float(px if px <= w // 2 else px - w)
    # Note: shifting mov by (dx, dy) aligns it to ref -> mov_x = ref_x - dx
    return dx, dy, peak_val


def _detect_harris_keypoints(img: np.ndarray, valid: np.ndarray, margin: int, max_pts: int = 48) -> List[Tuple[int, int]]:
    ix = sobel(img, axis=1, mode="reflect")
    iy = sobel(img, axis=0, mode="reflect")
    ixx = gaussian_filter(ix * ix, sigma=1.5)
    iyy = gaussian_filter(iy * iy, sigma=1.5)
    ixy = gaussian_filter(ix * iy, sigma=1.5)
    det = ixx * iyy - ixy * ixy
    trace = ixx + iyy
    resp = det - 0.04 * (trace * trace)
    resp[~valid] = 0.0
    if margin > 0:
        resp[:margin, :] = 0.0
        resp[-margin:, :] = 0.0
        resp[:, :margin] = 0.0
        resp[:, -margin:] = 0.0
    local_max = (resp == maximum_filter(resp, size=9)) & (resp > np.percentile(resp[valid], 85) if np.any(valid) else False)
    ys, xs = np.where(local_max)
    if len(xs) == 0:
        return []
    scores = resp[ys, xs]
    order = np.argsort(-scores)[:max_pts]
    return [(int(xs[i]), int(ys[i])) for i in order]


def _ncc_match_patch(
    ref: np.ndarray,
    mov: np.ndarray,
    valid_mov: np.ndarray,
    rx: int,
    ry: int,
    coarse_dx: float,
    coarse_dy: float,
    patch_r: int,
    search_r: int,
) -> Optional[Tuple[float, float, float]]:
    h, w = ref.shape
    patch = ref[ry - patch_r : ry + patch_r + 1, rx - patch_r : rx + patch_r + 1]
    p_std = float(np.std(patch))
    if p_std < 1e-3:
        return None
    patch_n = (patch - float(np.mean(patch))) / (p_std * patch.size)

    est_mx = int(round(rx - coarse_dx))
    est_my = int(round(ry - coarse_dy))
    best_ncc = -1.0
    best_xy = None
    for sy in range(-search_r, search_r + 1):
        my = est_my + sy
        if my - patch_r < 0 or my + patch_r >= h:
            continue
        for sx in range(-search_r, search_r + 1):
            mx = est_mx + sx
            if mx - patch_r < 0 or mx + patch_r >= w:
                continue
            if not np.all(valid_mov[my - patch_r : my + patch_r + 1, mx - patch_r : mx + patch_r + 1]):
                continue
            cand = mov[my - patch_r : my + patch_r + 1, mx - patch_r : mx + patch_r + 1]
            c_std = float(np.std(cand))
            if c_std < 1e-3:
                continue
            ncc = float(np.sum(patch_n * ((cand - float(np.mean(cand))) / c_std)))
            if ncc > best_ncc:
                best_ncc = ncc
                best_xy = (float(mx), float(my))

    if best_xy is None:
        return None
    return best_xy[0], best_xy[1], best_ncc


def _fit_transform(src_pts: np.ndarray, dst_pts: np.ndarray, model: str) -> Optional[np.ndarray]:
    """Fits 2x3 matrix M mapping src (moving) -> dst (reference) in metric coordinates."""
    n = len(src_pts)
    if model == "translation":
        if n < 1:
            return None
        d = np.mean(dst_pts - src_pts, axis=0)
        return np.array([[1.0, 0.0, d[0]], [0.0, 1.0, d[1]]], dtype=np.float64)

    if model == "similarity":
        if n < 2:
            return None
        src_c = np.mean(src_pts, axis=0)
        dst_c = np.mean(dst_pts, axis=0)
        s0 = src_pts - src_c
        d0 = dst_pts - dst_c
        denom = float(np.sum(s0 * s0))
        if denom < 1e-9:
            return None
        a = float(np.sum(s0[:, 0] * d0[:, 0] + s0[:, 1] * d0[:, 1])) / denom
        b = float(np.sum(s0[:, 0] * d0[:, 1] - s0[:, 1] * d0[:, 0])) / denom
        tx = dst_c[0] - (a * src_c[0] - b * src_c[1])
        ty = dst_c[1] - (b * src_c[0] + a * src_c[1])
        return np.array([[a, -b, tx], [b, a, ty]], dtype=np.float64)

    # Affine
    if n < 3:
        return None
    ones = np.ones((n, 1), dtype=np.float64)
    A = np.hstack([src_pts, ones])
    px, _, _, _ = np.linalg.lstsq(A, dst_pts[:, 0], rcond=None)
    py, _, _, _ = np.linalg.lstsq(A, dst_pts[:, 1], rcond=None)
    return np.vstack([px, py])


def _is_geometrically_acceptable(M: np.ndarray) -> Tuple[bool, Dict[str, float]]:
    a, b, tx = M[0]
    c, d, ty = M[1]
    det = a * d - b * c
    sx = math.hypot(a, c)
    sy = math.hypot(b, d)
    rot_deg = math.degrees(math.atan2(c, a))
    shear = abs((a * b + c * d) / max(1e-9, sx * sy))
    ok = (0.5 <= det <= 2.0) and (0.85 <= sx <= 1.15) and (0.85 <= sy <= 1.15) and (abs(rot_deg) <= 15.0) and (shear <= 0.08)
    return ok, {
        "scale_x": round(sx, 5),
        "scale_y": round(sy, 5),
        "rotation_deg": round(rot_deg, 4),
        "shear": round(shear, 5),
        "tx_m": round(float(tx), 4),
        "ty_m": round(float(ty), 4),
    }


def coregister_imagery_bytes(
    baseline_bytes: bytes,
    current_bytes: bytes,
    transform_model: str = "similarity",
    max_search_m: float = 15.0,
    max_rmse_m: float = 1.5,
    min_control_points: int = 6,
    min_inliers: int = 4,
    min_confidence: float = 0.45,
) -> Dict[str, Any]:
    """
    Co-registers current (moving) georeferenced imagery onto baseline (reference) imagery
    in a local projected metric CRS using Harris keypoints + FFT-guided NCC + RANSAC.
    Rejects comparisons when CRS is missing, overlap is insufficient, or residual error exceeds thresholds.
    """
    if not baseline_bytes or not current_bytes:
        return {"processing_status": "REGISTRATION_FAILED", "reason": "Empty raster input."}

    try:
        with MemoryFile(baseline_bytes) as mem_b, MemoryFile(current_bytes) as mem_c:
            with mem_b.open() as src_b, mem_c.open() as src_c:
                if src_b.crs is None or src_b.transform is None or src_c.crs is None or src_c.transform is None:
                    return {
                        "processing_status": "REGISTRATION_FAILED",
                        "registration_method": "NONE",
                        "reason": "One or both rasters lack CRS or affine geotransform.",
                    }

                crs_b = src_b.crs.to_string()
                crs_c = src_c.crs.to_string()
                fp_b = reproject_geom(box(*src_b.bounds), crs_b, "EPSG:4326")
                fp_c = reproject_geom(box(*src_c.bounds), crs_c, "EPSG:4326")
                if not fp_b.intersects(fp_c):
                    return {
                        "processing_status": "REGISTRATION_FAILED",
                        "registration_method": "NONE",
                        "reason": "Baseline and current imagery footprints do not overlap.",
                    }

                inter_4326 = fp_b.intersection(fp_c)
                metric_crs = select_local_utm_crs(inter_4326)
                inter_m = reproject_geom(inter_4326, "EPSG:4326", metric_crs)
                minx, miny, maxx, maxy = inter_m.bounds

                gsd_b = _estimate_gsd_meters(crs_b, src_b.transform, src_b.width, src_b.height)
                gsd_c = _estimate_gsd_meters(crs_c, src_c.transform, src_c.width, src_c.height)
                work_gsd = max(0.05, min(0.50, max(gsd_b, gsd_c)))

                w = int(min(1024, max(1, math.ceil((maxx - minx) / work_gsd))))
                h = int(min(1024, max(1, math.ceil((maxy - miny) / work_gsd))))
                if w < 32 or h < 32:
                    return {
                        "processing_status": "REGISTRATION_FAILED",
                        "registration_method": "NONE",
                        "reason": f"Overlapping grid too small ({w}x{h} px) for co-registration.",
                    }

                # Adjust work_gsd if capped at 1024
                gsd_x = (maxx - minx) / w
                gsd_y = (maxy - miny) / h
                work_gsd = (gsd_x + gsd_y) / 2.0
                dst_tf = from_origin(minx, maxy, gsd_x, gsd_y)

                ref_rgb = np.zeros((3, h, w), dtype=np.float32)
                mov_rgb = np.zeros((3, h, w), dtype=np.float32)
                for b_i in range(1, min(4, src_b.count + 1)):
                    reproject(src_b.read(b_i).astype(np.float32), ref_rgb[b_i - 1], src_transform=src_b.transform, src_crs=src_b.crs, dst_transform=dst_tf, dst_crs=metric_crs, resampling=Resampling.bilinear)
                for b_i in range(1, min(4, src_c.count + 1)):
                    reproject(src_c.read(b_i).astype(np.float32), mov_rgb[b_i - 1], src_transform=src_c.transform, src_crs=src_c.crs, dst_transform=dst_tf, dst_crs=metric_crs, resampling=Resampling.bilinear)

                mask_b_src = _extract_valid_pixel_mask(src_b).astype(np.uint8)
                mask_c_src = _extract_valid_pixel_mask(src_c).astype(np.uint8)
                mask_b_dst = np.zeros((h, w), dtype=np.uint8)
                mask_c_dst = np.zeros((h, w), dtype=np.uint8)
                reproject(mask_b_src, mask_b_dst, src_transform=src_b.transform, src_crs=src_b.crs, dst_transform=dst_tf, dst_crs=metric_crs, resampling=Resampling.nearest)
                reproject(mask_c_src, mask_c_dst, src_transform=src_c.transform, src_crs=src_c.crs, dst_transform=dst_tf, dst_crs=metric_crs, resampling=Resampling.nearest)

                valid_b = mask_b_dst > 0
                valid_c = mask_c_dst > 0
                valid_both = valid_b & valid_c
                if int(np.sum(valid_both)) < 32 * 32:
                    return {
                        "processing_status": "REGISTRATION_FAILED",
                        "registration_method": "NONE",
                        "reason": "Insufficient valid overlapping pixels after NoData exclusion.",
                    }

                ref_lum = _to_luminance(ref_rgb)
                mov_lum = _to_luminance(mov_rgb)

                # Step 1: Global FFT phase correlation for coarse shift
                coarse_dx_px, coarse_dy_px, phase_peak = _phase_correlation_shift(ref_lum, mov_lum, valid_both)
                coarse_shift_m = math.hypot(coarse_dx_px * gsd_x, coarse_dy_px * gsd_y)
                if coarse_shift_m > max_search_m:
                    coarse_dx_px, coarse_dy_px = 0.0, 0.0

                # Step 2: Harris keypoints + local NCC patch matching
                patch_r = max(4, min(8, min(h, w) // 16))
                search_r = max(3, min(10, int(round(3.0 / max(0.05, work_gsd)))))
                margin = patch_r + search_r + 2
                kps = _detect_harris_keypoints(ref_lum, valid_b, margin=margin, max_pts=48)

                src_pts_m: List[List[float]] = []
                dst_pts_m: List[List[float]] = []
                ncc_scores: List[float] = []

                for rx, ry in kps:
                    m = _ncc_match_patch(ref_lum, mov_lum, valid_c, rx, ry, coarse_dx_px, coarse_dy_px, patch_r, search_r)
                    if m is None or m[2] < 0.45:
                        continue
                    mx, my, ncc = m
                    # Convert pixel centers to metric CRS (X, Y)
                    rx_m = minx + (rx + 0.5) * gsd_x
                    ry_m = maxy - (ry + 0.5) * gsd_y
                    mx_m = minx + (mx + 0.5) * gsd_x
                    my_m = maxy - (my + 0.5) * gsd_y
                    src_pts_m.append([mx_m, my_m])
                    dst_pts_m.append([rx_m, ry_m])
                    ncc_scores.append(ncc)

                cp_count = len(src_pts_m)
                if cp_count < min_control_points:
                    return {
                        "processing_status": "REGISTRATION_FAILED",
                        "registration_method": f"HARRIS_NCC_RANSAC_{transform_model.upper()}",
                        "metric_crs": metric_crs,
                        "control_point_count": cp_count,
                        "inlier_count": 0,
                        "residual_error_m": None,
                        "registration_confidence": round(max(0.0, min(0.4, phase_peak)), 4),
                        "reason": f"Insufficient reliable control points ({cp_count} < {min_control_points}).",
                    }

                src_arr = np.array(src_pts_m, dtype=np.float64)
                dst_arr = np.array(dst_pts_m, dtype=np.float64)
                sample_k = 1 if transform_model == "translation" else (2 if transform_model == "similarity" else 3)

                rng = np.random.default_rng(42)
                best_inliers = np.zeros(cp_count, dtype=bool)
                best_M = None
                inlier_thresh_m = max(0.35, min(1.0, work_gsd * 3.0))

                for _ in range(150):
                    idx = rng.choice(cp_count, size=min(sample_k, cp_count), replace=False)
                    M_cand = _fit_transform(src_arr[idx], dst_arr[idx], transform_model)
                    if M_cand is None:
                        continue
                    ok_geom, _ = _is_geometrically_acceptable(M_cand)
                    if not ok_geom:
                        continue
                    pred = (M_cand[:, :2] @ src_arr.T).T + M_cand[:, 2]
                    errs = np.linalg.norm(pred - dst_arr, axis=1)
                    inl = errs <= inlier_thresh_m
                    if int(np.sum(inl)) > int(np.sum(best_inliers)):
                        best_inliers = inl
                        best_M = M_cand

                inlier_count = int(np.sum(best_inliers))
                if best_M is not None and inlier_count >= sample_k:
                    M_refit = _fit_transform(src_arr[best_inliers], dst_arr[best_inliers], transform_model)
                    if M_refit is not None:
                        ok_refit, _ = _is_geometrically_acceptable(M_refit)
                        if ok_refit:
                            best_M = M_refit

                if best_M is None or inlier_count < min_inliers:
                    return {
                        "processing_status": "REGISTRATION_FAILED",
                        "registration_method": f"HARRIS_NCC_RANSAC_{transform_model.upper()}",
                        "metric_crs": metric_crs,
                        "control_point_count": cp_count,
                        "inlier_count": inlier_count,
                        "residual_error_m": None,
                        "registration_confidence": 0.2,
                        "reason": f"RANSAC inlier count ({inlier_count} < {min_inliers}) failed quality gate.",
                    }

                pred_inl = (best_M[:, :2] @ src_arr[best_inliers].T).T + best_M[:, 2]
                errs_inl = np.linalg.norm(pred_inl - dst_arr[best_inliers], axis=1)
                rmse_m = round(float(np.sqrt(np.mean(errs_inl ** 2))), 4)
                mean_ncc = float(np.mean([ncc_scores[i] for i in range(cp_count) if best_inliers[i]]))
                inlier_ratio = inlier_count / max(1, cp_count)
                rmse_factor = max(0.0, 1.0 - (rmse_m / max(0.1, max_rmse_m * 1.5)))
                confidence = round(max(0.0, min(1.0, 0.45 * mean_ncc + 0.35 * inlier_ratio + 0.20 * rmse_factor)), 4)

                ok_geom, geom_meta = _is_geometrically_acceptable(best_M)
                # Compute origin-centered shift at overlap center
                cx_m = (minx + maxx) / 2.0
                cy_m = (miny + maxy) / 2.0
                c_pred = best_M[:, :2] @ np.array([cx_m, cy_m]) + best_M[:, 2]
                shift_dx_m = round(float(c_pred[0] - cx_m), 4)
                shift_dy_m = round(float(c_pred[1] - cy_m), 4)
                shift_total_m = round(math.hypot(shift_dx_m, shift_dy_m), 4)

                passed = ok_geom and (rmse_m <= max_rmse_m) and (confidence >= min_confidence)
                return {
                    "processing_status": "REGISTERED" if passed else "REGISTRATION_FAILED",
                    "registration_method": f"HARRIS_NCC_RANSAC_{transform_model.upper()}",
                    "transform_model": transform_model,
                    "metric_crs": metric_crs,
                    "control_point_count": cp_count,
                    "inlier_count": inlier_count,
                    "residual_error_m": rmse_m,
                    "max_residual_m": round(float(np.max(errs_inl)), 4),
                    "registration_confidence": confidence,
                    "estimated_shift_dx_m": shift_dx_m,
                    "estimated_shift_dy_m": shift_dy_m,
                    "estimated_shift_m": shift_total_m,
                    "estimated_transformation": {
                        "matrix_2x3": [[round(float(v), 8) for v in row] for row in best_M],
                        **geom_meta,
                    },
                    "reason": "Co-registration passed quality thresholds." if passed else f"Registration failed quality gate (RMSE={rmse_m} m, conf={confidence}).",
                }
    except Exception as exc:
        return {
            "processing_status": "REGISTRATION_FAILED",
            "registration_method": "NONE",
            "reason": f"Co-registration error: {exc}",
        }


def transform_crowns_to_reference(
    crowns_4326: List[Dict[str, Any]],
    registration_result: Dict[str, Any],
) -> List[Dict[str, Any]]:
    """Applies the estimated metric transformation (moving -> reference) to current crown geometries."""
    if registration_result.get("processing_status") != "REGISTERED":
        return crowns_4326
    est = registration_result.get("estimated_transformation") or {}
    mat = est.get("matrix_2x3")
    metric_crs = registration_result.get("metric_crs")
    if not mat or not metric_crs:
        return crowns_4326

    M = np.array(mat, dtype=np.float64)

    def _apply_m(coords: np.ndarray) -> np.ndarray:
        if len(coords) == 0:
            return coords
        return (M[:, :2] @ coords.T).T + M[:, 2]

    out: List[Dict[str, Any]] = []
    for c in crowns_4326:
        g_4326 = shape(c["crown_geometry"])
        g_m = reproject_geom(g_4326, "EPSG:4326", metric_crs)
        g_aligned_m = shapely_vec_transform(g_m, _apply_m)
        if not g_aligned_m.is_valid:
            g_aligned_m = make_valid(g_aligned_m)
        g_aligned_4326 = reproject_geom(g_aligned_m, metric_crs, "EPSG:4326")
        cent = g_aligned_4326.centroid
        out.append({
            **c,
            "crown_geometry": mapping(g_aligned_4326),
            "centroid_4326": [round(cent.x, 7), round(cent.y, 7)],
            "crown_area_sqm": compute_metric_area_sqm(g_aligned_4326),
        })
    return out
