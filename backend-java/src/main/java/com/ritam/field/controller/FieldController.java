package com.ritam.field.controller;

import com.ritam.field.service.FieldService;
import com.ritam.tree.dto.TreeDtos.TreeResponse;
import com.ritam.tree.entity.TreeStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/field")
@RequiredArgsConstructor
public class FieldController {

    private final FieldService fieldService;

    @PostMapping(value = "/trees/record", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> recordTree(
            @RequestParam("tree_tag") String treeTag,
            @RequestParam("project_id") UUID projectId,
            @RequestParam(value = "mitigation_action_id", required = false) UUID mitigationActionId,
            @RequestParam("species") String species,
            @RequestParam("lat") double lat,
            @RequestParam("lng") double lng,
            @RequestParam(value = "health_observations", required = false) String healthObservations,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                fieldService.recordTree(treeTag, projectId, mitigationActionId, species, lat, lng, healthObservations, file));
    }

    @PostMapping("/trees/{tag}/verify")
    @PreAuthorize("hasAnyRole('FIELD_OFFICER', 'AUTHORITY', 'ADMIN')")
    public ResponseEntity<TreeResponse> verifyTree(
            @PathVariable String tag,
            @RequestParam(required = false) TreeStatus status,
            @RequestParam(value = "survival_status", required = false) String survivalStatus,
            @RequestParam(required = false) String observations) {
        return ResponseEntity.ok(fieldService.verifyTreeByTag(tag, status, survivalStatus, observations));
    }

    @GetMapping("/records")
    public ResponseEntity<List<TreeResponse>> listRecords(
            @RequestParam(value = "project_id", required = false) UUID projectId) {
        return ResponseEntity.ok(fieldService.listFieldRecords(projectId));
    }

    @GetMapping("/records/{id}")
    public ResponseEntity<TreeResponse> getRecord(@PathVariable UUID id) {
        return ResponseEntity.ok(fieldService.getFieldRecord(id));
    }
}
