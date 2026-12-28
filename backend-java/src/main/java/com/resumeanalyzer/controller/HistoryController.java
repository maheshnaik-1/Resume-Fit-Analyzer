package com.resumeanalyzer.controller;

import com.resumeanalyzer.dto.AnalysisComparisonDto;
import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.dto.MessageResponse;
import com.resumeanalyzer.dto.ResumeHistoryItemDto;
import com.resumeanalyzer.security.AuthenticatedUser;
import com.resumeanalyzer.security.CurrentUserService;
import com.resumeanalyzer.service.AnalysisComparisonService;
import com.resumeanalyzer.service.HistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "History", description = "Endpoints for managing authenticated user resume analysis history")
public class HistoryController {

    private final HistoryService historyService;
    private final AnalysisComparisonService analysisComparisonService;
    private final CurrentUserService currentUserService;

    public HistoryController(
            HistoryService historyService,
            AnalysisComparisonService analysisComparisonService,
            CurrentUserService currentUserService
    ) {
        this.historyService = historyService;
        this.analysisComparisonService = analysisComparisonService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/history")
    @Operation(summary = "Get current user analysis history", description = "Retrieves all past resume analysis summaries for the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "List of history items returned successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<List<ResumeHistoryItemDto>> getMyHistory() {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(historyService.getHistory(currentUser.normalizedEmail()));
    }

    @GetMapping("/history/compare")
    @Operation(
            summary = "Compare two analysis records",
            description = "Compares two owned analyses ordered chronologically. Returns consistent 404 for both nonexistent and non-owned records."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Comparison returned successfully"),
            @ApiResponse(responseCode = "400", description = "Missing, invalid, or identical comparison IDs"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "404", description = "One or both history records not found")
    })
    public ResponseEntity<AnalysisComparisonDto> compareHistory(
            @Parameter(description = "First analysis record ID", required = true)
            @RequestParam(value = "baseId") Long baseId,
            @Parameter(description = "Second analysis record ID", required = true)
            @RequestParam(value = "targetId") Long targetId
    ) {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        AnalysisComparisonDto comparison = analysisComparisonService.compareAnalyses(
                baseId,
                targetId,
                currentUser.normalizedEmail()
        );
        return ResponseEntity.ok(comparison);
    }

    @GetMapping("/history/{email}")
    @Operation(summary = "Get user analysis history (legacy route)", description = "Retrieves history only when the supplied email matches the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "List of history items returned successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Forbidden: email does not match authenticated user")
    })
    public ResponseEntity<List<ResumeHistoryItemDto>> getHistory(
            @Parameter(description = "User account email address", required = true)
            @PathVariable("email") String email
    ) {
        AuthenticatedUser currentUser = currentUserService.requireMatchingEmail(email);
        List<ResumeHistoryItemDto> history = historyService.getHistory(currentUser.normalizedEmail());
        return ResponseEntity.ok(history);
    }

    @GetMapping("/history/result/{history_id}")
    @Operation(summary = "Get specific analysis result", description = "Retrieves the full analysis result JSON for an owned history record ID.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Full analysis result returned successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Forbidden: record belongs to another user"),
            @ApiResponse(responseCode = "404", description = "History record not found")
    })
    public ResponseEntity<AnalysisResponseDto> getHistoryResult(
            @Parameter(description = "Unique numeric ID of the history record", required = true)
            @PathVariable("history_id") Long historyId
    ) {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        AnalysisResponseDto result = historyService.getHistoryResult(historyId, currentUser.normalizedEmail());
        return ResponseEntity.ok(result);
    }

    @DeleteMapping("/history/{history_id}")
    @Operation(summary = "Delete an analysis history record", description = "Deletes an owned history record by its ID.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Record deleted successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Forbidden: record belongs to another user"),
            @ApiResponse(responseCode = "404", description = "History record not found")
    })
    public ResponseEntity<MessageResponse> deleteHistory(
            @Parameter(description = "Unique numeric ID of the history record to delete", required = true)
            @PathVariable("history_id") Long historyId
    ) {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        MessageResponse response = historyService.deleteHistory(historyId, currentUser.normalizedEmail());
        return ResponseEntity.ok(response);
    }
}
