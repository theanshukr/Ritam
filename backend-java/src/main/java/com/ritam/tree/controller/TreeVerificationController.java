package com.ritam.tree.controller;

import com.ritam.tree.entity.TreeObservationStage;
import com.ritam.tree.entity.TreeTemporalMatch;
import com.ritam.tree.service.TreeVerificationService;
import com.ritam.tree.service.TreeVerificationService.CompareStagesRequest;
import com.ritam.tree.service.TreeVerificationService.RegisterStageRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/tree-verification")
@RequiredArgsConstructor
public class TreeVerificationController {

    private final TreeVerificationService verificationService;

    @PostMapping("/stages")
    @ResponseStatus(HttpStatus.CREATED)
    public TreeObservationStage registerStage(
            @PathVariable UUID projectId,
            @RequestBody RegisterStageRequest request) {
        return verificationService.registerStage(projectId, request);
    }

    @GetMapping("/stages")
    public List<TreeObservationStage> listStages(@PathVariable UUID projectId) {
        return verificationService.listStages(projectId);
    }

    @PostMapping("/compare")
    public Map<String, Object> compareStages(
            @PathVariable UUID projectId,
            @RequestBody CompareStagesRequest request) {
        return verificationService.compareStages(projectId, request);
    }

    @GetMapping("/matches")
    public List<TreeTemporalMatch> listMatches(@PathVariable UUID projectId) {
        return verificationService.listMatches(projectId);
    }
}
