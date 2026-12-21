import json
from pathlib import Path
from typing import Any, Dict, List, Optional


class ModelRegistry:
    """File-backed model metadata registry supporting COCO & tree-specific checkpoints."""

    def __init__(self, registry_path: str):
        self.path = Path(registry_path)
        self._data = self._load()

    def _load(self) -> Dict[str, Any]:
        if self.path.exists():
            return json.loads(self.path.read_text(encoding="utf-8"))
        return {
            "active_detector_key": "rtdetr_coco_pretrained",
            "active_segmenter_key": "sam2_hiera_tiny",
            "models": [],
        }

    def save(self) -> None:
        self.path.parent.mkdir(parents=True, exist_ok=True)
        self.path.write_text(json.dumps(self._data, indent=2), encoding="utf-8")

    def list_models(self) -> List[Dict[str, Any]]:
        return list(self._data.get("models", []))

    def get_active_detector(self) -> Optional[Dict[str, Any]]:
        key = self._data.get("active_detector_key")
        for m in self.list_models():
            if m.get("key") == key:
                return m
        return None

    def get_active_segmenter(self) -> Optional[Dict[str, Any]]:
        key = self._data.get("active_segmenter_key")
        for m in self.list_models():
            if m.get("key") == key:
                return m
        return None

    def register_model(self, entry: Dict[str, Any], activate: bool = False) -> Dict[str, Any]:
        models = [m for m in self.list_models() if m.get("key") != entry.get("key")]
        models.append(entry)
        self._data["models"] = models
        if activate and entry.get("role") == "DETECTOR":
            self._data["active_detector_key"] = entry["key"]
        elif activate and entry.get("role") == "SEGMENTER":
            self._data["active_segmenter_key"] = entry["key"]
        self.save()
        return entry
