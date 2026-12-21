package com.ritam.tree.controller;

import com.ritam.tree.dto.TreeDtos.*;
import com.ritam.tree.service.TreeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trees")
@RequiredArgsConstructor
public class TreeController {

    private final TreeService treeService;

    @PostMapping({"", "/"})
    public ResponseEntity<TreeResponse> create(@Valid @RequestBody TreeCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(treeService.createTree(request));
    }

    @GetMapping({"", "/"})
    public ResponseEntity<List<TreeResponse>> list(@RequestParam(value = "project_id", required = false) UUID projectId) {
        return ResponseEntity.ok(treeService.listTrees(projectId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TreeResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(treeService.getTree(id));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<TreeVerificationHistoryResponse>> history(@PathVariable UUID id) {
        return ResponseEntity.ok(treeService.getHistory(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<TreeResponse> update(@PathVariable UUID id, @Valid @RequestBody TreeUpdateRequest request) {
        return ResponseEntity.ok(treeService.updateTree(id, request));
    }
}
