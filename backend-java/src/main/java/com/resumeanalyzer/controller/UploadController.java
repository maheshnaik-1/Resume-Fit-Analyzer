package com.resumeanalyzer.controller;

import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.security.AuthenticatedUser;
import com.resumeanalyzer.security.CurrentUserService;
import com.resumeanalyzer.service.UploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Tag(name = "Resume Analysis", description = "Endpoints for uploading and analyzing resumes against target job profiles")
public class UploadController {

    private final UploadService uploadService;
    private final CurrentUserService currentUserService;

    @Autowired
    public UploadController(UploadService uploadService, CurrentUserService currentUserService) {
        this.uploadService = uploadService;
        this.currentUserService = currentUserService;
    }

    @PostMapping(
            value = "/upload",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @Operation(
            summary = "Upload and analyze resume",
            description = "Extracts text from uploaded PDF, scores against company and role requirements, and computes ATS metrics for the authenticated user."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Resume analyzed successfully",
                    content = @Content(schema = @Schema(implementation = AnalysisResponseDto.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Validation failure, corrupt PDF, or missing required fields"
            ),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Supplied email does not match authenticated user")
    })
    public ResponseEntity<AnalysisResponseDto> uploadResume(
            @Parameter(description = "Resume PDF file to analyze (max 5 MB)", required = true)
            @RequestParam(value = "file", required = false) MultipartFile file,
            @Parameter(description = "Optional target job description text")
            @RequestParam(value = "job_description", required = false, defaultValue = "") String jobDescription,
            @Parameter(description = "Optional legacy email parameter; ignored as identity proof and rejected with 403 if mismatched")
            @RequestParam(value = "email", required = false, defaultValue = "") String email,
            @Parameter(description = "Target company name", required = true)
            @RequestParam(value = "company", required = false, defaultValue = "") String company,
            @Parameter(description = "Target job role name", required = true)
            @RequestParam(value = "role", required = false, defaultValue = "") String role,
            @Parameter(description = "Optional opt-in flag to include transient, sanitized skill evidence summaries in the response (default false; never persisted)")
            @RequestParam(value = "includeEvidence", required = false, defaultValue = "false") boolean includeEvidence
    ) {
        // Resolve authoritative current user strictly from immutable JWT userId -> DB lookup.
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        if (email != null && !email.trim().isEmpty()) {
            currentUserService.assertOwnsEmail(currentUser, email);
        }
        AnalysisResponseDto response = uploadService.processUpload(
                file,
                jobDescription,
                currentUser.normalizedEmail(),
                company,
                role,
                includeEvidence
        );
        return ResponseEntity.ok(response);
    }
}

