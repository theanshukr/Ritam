package com.ritam.integration.ai;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

public interface QwenDocumentClient {

    JsonNode extractDocument(String documentId, List<Map<String, Object>> pages);
}
