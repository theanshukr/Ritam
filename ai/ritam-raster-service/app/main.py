import base64
import json
from typing import Any, Dict, List, Optional
import numpy as np
from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from pydantic import BaseModel

from app.processor import compute_change_detection, compute_ndvi_stats, process_geotiff_bytes, validate_crs

app = FastAPI(title="RITAM Raster Processing Service", version="1.0.0")


class NdviProcessRequest(BaseModel):
    crs: str = "EPSG:4326"
    nodata_value: Optional[float] = None
    red_band: List[List[float]]
    nir_band: List[List[float]]
    scl_band: Optional[List[List[int]]] = None
    boundary_geojson: Optional[Dict[str, Any]] = None
    bbox: Optional[List[float]] = None


@app.get("/health")
def health():
    return {"status": "UP", "service": "ritam-raster-service"}


@app.post("/process/ndvi")
def process_ndvi(req: NdviProcessRequest) -> Dict[str, Any]:
    try:
        crs = validate_crs(req.crs)
        red = np.array(req.red_band, dtype=np.float64)
        nir = np.array(req.nir_band, dtype=np.float64)
        scl = np.array(req.scl_band, dtype=np.int32) if req.scl_band is not None else None
        stats = compute_ndvi_stats(
            red, nir, scl, req.nodata_value, req.boundary_geojson, req.bbox
        )
        stats["crs"] = crs
        return stats
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/process/geotiff")
async def process_geotiff(
    file: UploadFile = File(...),
    boundary_geojson: Optional[str] = Form(default=None),
) -> Dict[str, Any]:
    try:
        raw = await file.read()
        boundary = json.loads(boundary_geojson) if boundary_geojson else None
        stats = process_geotiff_bytes(raw, boundary_geojson=boundary)
        return stats
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/process/change-detection")
async def process_change_detection(
    baseline_file: UploadFile = File(...),
    current_file: UploadFile = File(...),
    decline_threshold: float = Form(default=-0.15),
    gain_threshold: float = Form(default=0.15),
    boundary_geojson: Optional[str] = Form(default=None),
) -> Dict[str, Any]:
    try:
        base_raw = await baseline_file.read()
        curr_raw = await current_file.read()
        boundary = json.loads(boundary_geojson) if boundary_geojson else None
        return compute_change_detection(
            baseline_bytes=base_raw,
            current_bytes=curr_raw,
            decline_threshold=decline_threshold,
            gain_threshold=gain_threshold,
            boundary_geojson=boundary,
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
