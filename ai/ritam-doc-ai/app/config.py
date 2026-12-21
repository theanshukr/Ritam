from functools import lru_cache
from pydantic_settings import BaseSettings, SettingsConfigDict


class RitamDocAiSettings(BaseSettings):
    model_config = SettingsConfigDict(
        env_prefix="RITAM_QWEN_",
        env_file=".env",
        extra="ignore",
    )

    service_name: str = "ritam-qwen-doc-ai"
    service_version: str = "1.0.0"
    host: str = "127.0.0.1"
    port: int = 8093
    log_level: str = "INFO"

    # Reuses the existing Qwen/Qwen3-VL-2B-Instruct snapshot already on disk
    model_id: str = "Qwen/Qwen3-VL-2B-Instruct"
    model_dir: str = r"C:\Users\MANIK MEHRA\ordexa\ai-service\models"
    local_files_only: bool = True
    quantization_mode: str = "auto"   # auto | nf4_4bit | fp16 | bf16 | cpu_fp32
    device_preference: str = "auto"   # auto | cuda | cpu
    max_new_tokens: int = 1536
    temperature: float = 0.05
    max_chars_per_chunk: int = 7500
    overlap_pages: int = 1


@lru_cache
def get_settings() -> RitamDocAiSettings:
    return RitamDocAiSettings()
