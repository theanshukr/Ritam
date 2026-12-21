import base64
import io
from typing import Any, Dict, List
from PIL import ExifTags, Image, ImageDraw


def open_and_validate_image(image_bytes: bytes) -> Image.Image:
    if not image_bytes:
        raise ValueError("Uploaded image is empty")
    try:
        img = Image.open(io.BytesIO(image_bytes))
        img.verify()
        img = Image.open(io.BytesIO(image_bytes)).convert("RGB")
        return img
    except Exception as exc:
        raise ValueError(f"Invalid or corrupted image file: {exc}")


def extract_exif_metadata(image_bytes: bytes) -> Dict[str, Any]:
    meta: Dict[str, Any] = {"has_exif": False}
    try:
        with Image.open(io.BytesIO(image_bytes)) as img:
            meta["width"] = img.width
            meta["height"] = img.height
            meta["format"] = img.format
            raw_exif = img.getexif()
            if raw_exif:
                meta["has_exif"] = True
                parsed = {}
                for tag_id, value in raw_exif.items():
                    tag_name = ExifTags.TAGS.get(tag_id, str(tag_id))
                    if isinstance(value, (str, int, float)):
                        parsed[tag_name] = value
                meta["tags"] = parsed
    except Exception:
        pass
    return meta


def render_annotated_png_b64(image: Image.Image, detections: List[Dict[str, Any]]) -> str:
    annotated = image.copy()
    draw = ImageDraw.Draw(annotated)
    for det in detections:
        box = det.get("bbox_xyxy")
        if not box or len(box) != 4:
            continue
        x1, y1, x2, y2 = box
        draw.rectangle([x1, y1, x2, y2], outline=(22, 163, 74), width=3)
        label = f"{det.get('class_name', 'obj')} {det.get('confidence', 0):.2f}"
        draw.text((x1 + 4, max(2, y1 - 14)), label, fill=(22, 163, 74))

    buf = io.BytesIO()
    annotated.save(buf, format="PNG")
    return base64.b64encode(buf.getvalue()).decode("ascii")
