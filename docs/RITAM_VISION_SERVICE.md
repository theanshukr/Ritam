# RITAM Vision Service (`ai/ritam-vision-service`)

Modular FastAPI computer vision microservice running on port `8095`.

## Endpoints
- `GET /health` — Service health & Apache-2.0 license compliance status
- `GET /models/status` — Loaded status and device (`cpu` / `cuda`) for detector and SAM 2.1 segmenter
- `POST /detect` — Apache-2.0 RT-DETR object detection + annotated PNG output
- `POST /segment` — Meta SAM 2.1 promptable segmentation from bounding boxes
- `POST /analyze-evidence` — Combined EXIF + detection + SAM 2.1 segmentation + annotated PNG (supports `async_mode=true`)
- `GET /jobs/{job_id}` — Poll asynchronous vision analysis job

## Startup Commands
```powershell
cd ai\ritam-vision-service
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8095
```
