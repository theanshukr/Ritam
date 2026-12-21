from typing import Any, Dict, List, Optional, Tuple
import numpy as np
from PIL import Image
from pyproj import Transformer
import rasterio
from rasterio.features import shapes
from rasterio.io import MemoryFile
from shapely.geometry import MultiPolygon, Polygon, mapping, shape
from shapely.ops import transform as shapely_transform
from shapely.validation import make_valid


def extract_georef_and_preview(raw_bytes: bytes) -> Dict[str, Any]:
    """
    Detects whether uploaded bytes are a georeferenced GeoTIFF/orthomosaic.
    Returns input_mode ('GEOREFERENCED_GEOTIFF' or 'FIELD_PHOTO'), transform, crs, and RGB PIL image.
    """
    try:
        with MemoryFile(raw_bytes) as memfile:
            with memfile.open() as src:
                if src.crs is not None and src.transform is not None:
                    count = min(3, src.count)
                    bands = src.read(list(range(1, count + 1)))
                    if count == 1:
                        bands = np.repeat(bands, 3, axis=0)
                    rgb = np.transpose(bands, (1, 2, 0)).astype(np.float32)
                    max_v = float(np.nanmax(rgb)) if rgb.size else 1.0
                    if max_v > 255.0:
                        rgb = np.clip((rgb / max_v) * 255.0, 0, 255)
                    elif max_v <= 1.0:
                        rgb = np.clip(rgb * 255.0, 0, 255)
                    pil_img = Image.fromarray(rgb.astype(np.uint8), mode="RGB")
                    return {
                        "input_mode": "GEOREFERENCED_GEOTIFF",
                        "georeferenced": True,
                        "crs": src.crs.to_string(),
                        "transform": src.transform,
                        "image": pil_img,
                    }
    except Exception:
        pass

    return {
        "input_mode": "FIELD_PHOTO",
        "georeferenced": False,
        "crs": None,
        "transform": None,
        "image": None,
    }


def mask_to_epsg4326_geojson(
    binary_mask: np.ndarray,
    affine_transform: Any,
    source_crs: str,
    simplify_tolerance_px: float = 0.0,
) -> Optional[Dict[str, Any]]:
    """
    Vectorizes a binary mask using a real affine transform and reprojects to EPSG:4326.
    Returns None if no valid polygon is produced.
    """
    if binary_mask is None or not np.any(binary_mask):
        return None
    if affine_transform is None or not source_crs:
        return None

    polys: List[Polygon] = []
    for geom_dict, val in shapes(binary_mask.astype(np.uint8), mask=binary_mask.astype(bool), transform=affine_transform):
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

    merged = polys[0] if len(polys) == 1 else MultiPolygon(polys)
    if simplify_tolerance_px > 0:
        merged = merged.simplify(simplify_tolerance_px, preserve_topology=True)
    if not merged.is_valid:
        merged = make_valid(merged)
    if merged.is_empty:
        return None

    if source_crs.upper() != "EPSG:4326":
        transformer = Transformer.from_crs(source_crs, "EPSG:4326", always_xy=True)
        merged = shapely_transform(transformer.transform, merged)
        if not merged.is_valid:
            merged = make_valid(merged)
        if merged.is_empty:
            return None

    return mapping(merged)
