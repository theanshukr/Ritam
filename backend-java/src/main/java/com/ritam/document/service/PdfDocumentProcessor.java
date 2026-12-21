package com.ritam.document.service;

import com.ritam.document.entity.DocumentPage;
import com.ritam.integration.ai.PaddleOcrClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PdfDocumentProcessor {

    private static final int MIN_DIGITAL_CHARS = 40;
    private final PaddleOcrClient paddleOcrClient;

    public List<DocumentPage> processPdf(UUID documentId, byte[] pdfBytes) throws IOException {
        List<DocumentPage> pages = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            PDFRenderer renderer = new PDFRenderer(doc);
            int totalPages = doc.getNumberOfPages();

            for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
                int pageNum = pageIndex + 1;
                PDPage pdPage = doc.getPage(pageIndex);
                int rotation = pdPage.getRotation();

                stripper.setStartPage(pageNum);
                stripper.setEndPage(pageNum);
                String digitalText = stripper.getText(doc);
                String cleanedDigital = digitalText != null ? digitalText.trim() : "";

                if (isReliableDigitalText(cleanedDigital)) {
                    pages.add(DocumentPage.builder()
                            .documentId(documentId)
                            .pageNumber(pageNum)
                            .extractionMethod("PDFBOX_DIGITAL")
                            .rawText(cleanedDigital)
                            .normalizedText(normalizeText(cleanedDigital))
                            .ocrConfidence(1.0)
                            .tablesJson(extractSimpleTables(cleanedDigital))
                            .rotationDegrees(rotation)
                            .build());
                } else {
                    // Scanned or image-only page: render at 200 DPI and route to existing PaddleOCR
                    BufferedImage img = renderer.renderImageWithDPI(pageIndex, 200f, ImageType.RGB);
                    byte[] pngBytes = toPng(img);
                    try {
                        PaddleOcrClient.OcrResult ocr = paddleOcrClient.extractPageImage(
                                pngBytes, documentId.toString(), pageNum, "en");
                        String ocrText = ocr.rawText() != null ? ocr.rawText().trim() : "";
                        String method = ocrText.isEmpty() ? "EMPTY" : "PADDLE_OCR";
                        pages.add(DocumentPage.builder()
                                .documentId(documentId)
                                .pageNumber(pageNum)
                                .extractionMethod(method)
                                .rawText(ocrText)
                                .normalizedText(normalizeText(ocrText))
                                .ocrConfidence(ocr.overallConfidence())
                                .boundingBoxesJson(ocr.lines())
                                .tablesJson(extractSimpleTables(ocrText))
                                .rotationDegrees(rotation)
                                .build());
                    } catch (Exception ex) {
                        log.warn("PaddleOCR fallback failed on doc={} page={}: {}", documentId, pageNum, ex.getMessage());
                        pages.add(DocumentPage.builder()
                                .documentId(documentId)
                                .pageNumber(pageNum)
                                .extractionMethod(cleanedDigital.isEmpty() ? "EMPTY" : "PDFBOX_PARTIAL")
                                .rawText(cleanedDigital)
                                .normalizedText(normalizeText(cleanedDigital))
                                .ocrConfidence(0.0)
                                .rotationDegrees(rotation)
                                .build());
                    }
                }
            }
        }
        return pages;
    }

    private boolean isReliableDigitalText(String text) {
        if (text == null) return false;
        String nonWs = text.replaceAll("\\s+", "");
        return nonWs.length() >= MIN_DIGITAL_CHARS;
    }

    private String normalizeText(String text) {
        if (text == null) return "";
        return text.replaceAll("\\r\\n", "\n")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private List<Map<String, Object>> extractSimpleTables(String text) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (text == null) return rows;
        String[] lines = text.split("\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.contains("|") || line.matches(".*\\d+\\.\\d+.*\\d+\\.\\d+.*")) {
                rows.add(Map.of("line_number", i + 1, "raw_row", line));
            }
        }
        return rows;
    }

    private byte[] toPng(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
