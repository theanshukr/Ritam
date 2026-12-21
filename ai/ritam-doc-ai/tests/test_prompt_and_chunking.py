from app.prompt_builder import build_chunk_prompt, extract_and_parse_json


def test_extract_and_parse_json_strips_markdown_fence():
    raw = """```json
    {"document_id": "123", "project": {"name": "Test"}, "obligations": []}
    ```"""
    parsed = extract_and_parse_json(raw)
    assert parsed["document_id"] == "123"
    assert parsed["project"]["name"] == "Test"


def test_build_chunk_prompt_preserves_page_markers():
    prompt = build_chunk_prompt("doc-1", [{"page_number": 3, "extraction_method": "PADDLE_OCR", "text": "Plant 500 trees"}])
    assert "PAGE 3 (PADDLE_OCR)" in prompt
    assert "Plant 500 trees" in prompt
