import os
import threading
import time
from typing import Any, Dict, List

import torch
from transformers import AutoModelForImageTextToText, AutoProcessor, BitsAndBytesConfig

from app.config import RitamDocAiSettings
from app.prompt_builder import (
    SYSTEM_PROMPT,
    build_change_interpretation_prompt,
    build_chunk_prompt,
    build_risk_interpretation_prompt,
    extract_and_parse_json,
)

try:
    from transformers import Qwen3VLForConditionalGeneration
except ImportError:
    Qwen3VLForConditionalGeneration = AutoModelForImageTextToText


class RitamQwenDocumentEngine:
    """
    Reuses the existing local Qwen/Qwen3-VL-2B-Instruct snapshot on disk (local_files_only=True).
    """

    def __init__(self, settings: RitamDocAiSettings):
        self.settings = settings
        self._lock = threading.Lock()
        self._model = None
        self._processor = None
        self._ready = False
        self._device_used = "cpu"
        self._quantization_used = "cpu_fp32"
        self._startup_ms = 0

    @property
    def is_ready(self) -> bool:
        return self._ready

    def initialize(self) -> None:
        t0 = time.perf_counter()
        cache_dir = os.path.abspath(self.settings.model_dir)
        os.environ["HF_HOME"] = cache_dir

        cuda_ok = torch.cuda.is_available() and self.settings.device_preference != "cpu"
        qmode = self.settings.quantization_mode.strip().lower()

        if cuda_ok:
            if qmode in ("auto", "nf4_4bit", "4bit"):
                try:
                    bnb_cfg = BitsAndBytesConfig(
                        load_in_4bit=True,
                        bnb_4bit_quant_type="nf4",
                        bnb_4bit_compute_dtype=torch.float16,
                        bnb_4bit_use_double_quant=True,
                    )
                    self._model = Qwen3VLForConditionalGeneration.from_pretrained(
                        self.settings.model_id,
                        quantization_config=bnb_cfg,
                        device_map={"": 0},
                        cache_dir=cache_dir,
                        local_files_only=self.settings.local_files_only,
                        use_kernels=False,
                    )
                    self._quantization_used = "nf4_4bit"
                    self._device_used = f"cuda:0 ({torch.cuda.get_device_name(0)})"
                except Exception:
                    self._model = Qwen3VLForConditionalGeneration.from_pretrained(
                        self.settings.model_id,
                        torch_dtype=torch.float16,
                        device_map={"": 0},
                        cache_dir=cache_dir,
                        local_files_only=self.settings.local_files_only,
                        use_kernels=False,
                    )
                    self._quantization_used = "fp16"
                    self._device_used = f"cuda:0 ({torch.cuda.get_device_name(0)})"
            else:
                self._model = Qwen3VLForConditionalGeneration.from_pretrained(
                    self.settings.model_id,
                    torch_dtype=torch.float16,
                    device_map={"": 0},
                    cache_dir=cache_dir,
                    local_files_only=self.settings.local_files_only,
                    use_kernels=False,
                )
                self._quantization_used = "fp16"
                self._device_used = f"cuda:0 ({torch.cuda.get_device_name(0)})"
        else:
            self._model = Qwen3VLForConditionalGeneration.from_pretrained(
                self.settings.model_id,
                torch_dtype=torch.float32,
                cache_dir=cache_dir,
                local_files_only=self.settings.local_files_only,
                use_kernels=False,
            )
            self._quantization_used = "cpu_fp32"
            self._device_used = "cpu"

        self._processor = AutoProcessor.from_pretrained(
            self.settings.model_id,
            cache_dir=cache_dir,
            local_files_only=self.settings.local_files_only,
        )
        self._model.eval()
        self._ready = True
        self._startup_ms = int((time.perf_counter() - t0) * 1000)

    def extract_document(self, document_id: str, pages: List[Dict[str, Any]]) -> Dict[str, Any]:
        chunks = self._split_into_overlapping_chunks(pages)
        merged: Dict[str, Any] = {
            "document_id": document_id,
            "project": {},
            "geography": {"coordinates": [], "survey_references": [], "affected_zones": []},
            "vegetation": {},
            "deadlines": [],
            "obligations": [],
            "regulatory_references": [],
            "missing_information": [],
            "contradictions": [],
        }

        for chunk in chunks:
            prompt = build_chunk_prompt(document_id, chunk)
            raw_text = self._generate(prompt)
            parsed = extract_and_parse_json(raw_text)
            self._merge_extraction(merged, parsed)

        return merged

    def _split_into_overlapping_chunks(self, pages: List[Dict[str, Any]]) -> List[List[Dict[str, Any]]]:
        max_chars = self.settings.max_chars_per_chunk
        chunks: List[List[Dict[str, Any]]] = []
        current: List[Dict[str, Any]] = []
        current_chars = 0

        for p in pages:
            plen = len(p.get("text", ""))
            if current and current_chars + plen > max_chars:
                chunks.append(current)
                overlap = current[-self.settings.overlap_pages :] if self.settings.overlap_pages > 0 else []
                current = list(overlap)
                current_chars = sum(len(x.get("text", "")) for x in current)
            current.append(p)
            current_chars += plen

        if current:
            chunks.append(current)
        return chunks

    def _generate(self, user_prompt: str) -> str:
        messages = [
            {"role": "system", "content": [{"type": "text", "text": SYSTEM_PROMPT}]},
            {"role": "user", "content": [{"type": "text", "text": user_prompt}]},
        ]
        with self._lock:
            text_input = self._processor.apply_chat_template(
                messages, tokenize=False, add_generation_prompt=True
            )
            inputs = self._processor(text=[text_input], padding=True, return_tensors="pt")
            target_device = self._model.device if hasattr(self._model, "device") else "cpu"
            inputs = {k: v.to(target_device) for k, v in inputs.items()}

            with torch.no_grad():
                generated_ids = self._model.generate(
                    **inputs,
                    max_new_tokens=self.settings.max_new_tokens,
                    temperature=self.settings.temperature,
                    do_sample=False,
                )
            trimmed = generated_ids[0][inputs["input_ids"].shape[1] :]
            return self._processor.decode(trimmed, skip_special_tokens=True)

    def _merge_extraction(self, target: Dict[str, Any], incoming: Dict[str, Any]) -> None:
        if isinstance(incoming.get("project"), dict):
            for k, v in incoming["project"].items():
                if v is not None and target["project"].get(k) is None:
                    target["project"][k] = v
                elif v is not None and target["project"].get(k) is not None and str(target["project"][k]) != str(v):
                    target["contradictions"].append({"field": f"project.{k}", "statements": [target["project"][k], v]})

        if isinstance(incoming.get("geography"), dict):
            geo_in = incoming["geography"]
            target["geography"]["coordinates"].extend(geo_in.get("coordinates") or [])
            target["geography"]["survey_references"].extend(geo_in.get("survey_references") or [])
            target["geography"]["affected_zones"].extend(geo_in.get("affected_zones") or [])
            for k in ("coordinate_reference_system", "datum", "boundary_description"):
                if geo_in.get(k) and not target["geography"].get(k):
                    target["geography"][k] = geo_in[k]

        if isinstance(incoming.get("vegetation"), dict):
            for k, v in incoming["vegetation"].items():
                if v is not None and target["vegetation"].get(k) is None:
                    target["vegetation"][k] = v

        for list_key in ("deadlines", "obligations", "regulatory_references", "missing_information", "contradictions"):
            if isinstance(incoming.get(list_key), list):
                target[list_key].extend(incoming[list_key])

    def interpret_change(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        prompt = build_change_interpretation_prompt(payload)
        raw_text = self._generate(prompt)
        return extract_and_parse_json(raw_text)

    def interpret_risk(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        prompt = build_risk_interpretation_prompt(payload)
        raw_text = self._generate(prompt)
        return extract_and_parse_json(raw_text)
