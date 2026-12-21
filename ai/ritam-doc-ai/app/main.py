from contextlib import asynccontextmanager
from typing import Any, Dict, List, Optional

from fastapi import FastAPI
from fastapi.responses import JSONResponse
from pydantic import BaseModel

from app.config import get_settings
from app.engine import RitamQwenDocumentEngine

settings = get_settings()
engine: Optional[RitamQwenDocumentEngine] = None


class PagePayload(BaseModel):
    page_number: int
    text: str
    extraction_method: str = "PDFBOX_DIGITAL"
    ocr_confidence: Optional[float] = None


class DocumentExtractionRequest(BaseModel):
    document_id: str
    pages: List[PagePayload]


@asynccontextmanager
async def lifespan(_app: FastAPI):
    global engine
    engine = RitamQwenDocumentEngine(settings)
    engine.initialize()
    yield


app = FastAPI(title="RITAM Qwen Document Intelligence Service", version=settings.service_version, lifespan=lifespan)


@app.get("/health")
def health():
    return {
        "status": "UP" if engine and engine.is_ready else "INITIALIZING",
        "model_id": settings.model_id,
        "model_dir": settings.model_dir,
        "local_files_only": settings.local_files_only,
    }


@app.get("/ready")
def ready():
    if engine is None or not engine.is_ready:
        return JSONResponse(status_code=503, content={"ready": False})
    return {"ready": True}


@app.post("/extract-document")
def extract_document(req: DocumentExtractionRequest) -> Dict[str, Any]:
    if engine is None or not engine.is_ready:
        return JSONResponse(status_code=503, content={"error": "Qwen engine not ready"})
    return engine.extract_document(req.document_id, [p.model_dump() for p in req.pages])


@app.post("/interpret-change")
def interpret_change(payload: Dict[str, Any]) -> Dict[str, Any]:
    if engine is None or not engine.is_ready:
        return JSONResponse(status_code=503, content={"error": "Qwen engine not ready"})
    return engine.interpret_change(payload)


@app.post("/interpret-risk")
def interpret_risk(payload: Dict[str, Any]) -> Dict[str, Any]:
    if engine is None or not engine.is_ready:
        return JSONResponse(status_code=503, content={"error": "Qwen engine not ready"})
    return engine.interpret_risk(payload)
