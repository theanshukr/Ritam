from typing import Any, Iterator, Tuple
import numpy as np
from rasterio.io import MemoryFile
from rasterio.windows import Window


def generate_overlapping_tiles(
    raw_bytes: bytes,
    tile_size: int = 512,
    overlap: int = 64,
) -> Iterator[Tuple[np.ndarray, int, int, Any]]:
    """
    Streams overlapping RGB tiles from a GeoTIFF without loading the full orthomosaic into GPU memory.
    Yields (rgb_uint8_hwc, x_off, y_off, tile_affine_transform).
    """
    stride = max(1, tile_size - overlap)
    with MemoryFile(raw_bytes) as mem:
        with mem.open() as src:
            w, h = src.width, src.height
            for y_off in range(0, h, stride):
                win_h = min(tile_size, h - y_off)
                for x_off in range(0, w, stride):
                    win_w = min(tile_size, w - x_off)
                    window = Window(x_off, y_off, win_w, win_h)
                    bands = src.read([1, 2, 3], window=window)
                    rgb = np.transpose(bands, (1, 2, 0)).astype(np.float32)
                    max_v = float(np.nanmax(rgb)) if rgb.size else 1.0
                    if max_v > 255.0:
                        rgb = np.clip((rgb / max_v) * 255.0, 0, 255)
                    elif max_v <= 1.0:
                        rgb = np.clip(rgb * 255.0, 0, 255)
                    tile_tf = src.window_transform(window)
                    yield rgb.astype(np.uint8), x_off, y_off, tile_tf
                    if x_off + win_w >= w:
                        break
                if y_off + win_h >= h:
                    break
