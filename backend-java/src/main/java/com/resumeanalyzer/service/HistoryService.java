package com.resumeanalyzer.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.dto.MessageResponse;
import com.resumeanalyzer.dto.ResumeHistoryItemDto;
import com.resumeanalyzer.entity.ResumeHistory;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.repository.NotificationRepository;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class HistoryService {

    private final ResumeHistoryRepository resumeHistoryRepository;
    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper;

    public HistoryService(
            ResumeHistoryRepository resumeHistoryRepository,
            NotificationRepository notificationRepository,
            ObjectMapper objectMapper
    ) {
        this.resumeHistoryRepository = resumeHistoryRepository;
        this.notificationRepository = notificationRepository;
        this.objectMapper = objectMapper;
    }

    public List<ResumeHistoryItemDto> getHistory(String email) {
        if (email == null) {
            return Collections.emptyList();
        }
        String normalizedEmail = email.trim().toLowerCase();
        List<ResumeHistory> records = resumeHistoryRepository.findByEmailOrderByAnalyzedAtDesc(normalizedEmail);
        return records.stream()
                .map(r -> new ResumeHistoryItemDto(
                        r.getId(),
                        r.getCompany(),
                        r.getRole(),
                        r.getAtsScore(),
                        r.getAnalyzedAt()
                ))
                .collect(Collectors.toList());
    }

    public AnalysisResponseDto getHistoryResult(Long historyId) {
        if (historyId == null) {
            throw new ResourceNotFoundException("History record not found");
        }
        Optional<ResumeHistory> historyOpt = resumeHistoryRepository.findById(historyId);
        if (historyOpt.isEmpty() || historyOpt.get().getResultJson() == null || historyOpt.get().getResultJson().isBlank()) {
            throw new ResourceNotFoundException("History record not found");
        }
        return parseResultJson(historyOpt.get());
    }

    public AnalysisResponseDto getHistoryResult(Long historyId, String ownerEmail) {
        if (historyId == null) {
            throw new ResourceNotFoundException("History record not found");
        }
        ResumeHistory record = resumeHistoryRepository.findById(historyId)
                .orElseThrow(() -> new ResourceNotFoundException("History record not found"));

        assertOwnership(record, ownerEmail);

        if (record.getResultJson() == null || record.getResultJson().isBlank()) {
            throw new ResourceNotFoundException("History record not found");
        }
        return parseResultJson(record);
    }

    @Transactional
    public MessageResponse deleteHistory(Long historyId) {
        if (historyId == null || !resumeHistoryRepository.existsById(historyId)) {
            throw new ResourceNotFoundException("History record not found");
        }
        resumeHistoryRepository.deleteById(historyId);
        return new MessageResponse("History deleted successfully");
    }

    @Transactional
    public MessageResponse deleteHistory(Long historyId, String ownerEmail) {
        if (historyId == null) {
            throw new ResourceNotFoundException("History record not found");
        }
        ResumeHistory record = resumeHistoryRepository.findById(historyId)
                .orElseThrow(() -> new ResourceNotFoundException("History record not found"));

        assertOwnership(record, ownerEmail);

        String normalizedOwner = ownerEmail != null ? ownerEmail.trim().toLowerCase() : "";
        // Remove only exact history_id-linked notification(s) owned by this user inside the same transaction.
        // Legacy notifications (history_id IS NULL), unrelated notifications, and other users' rows stay untouched.
        notificationRepository.deleteByNormalizedEmailAndHistoryId(normalizedOwner, historyId);
        resumeHistoryRepository.deleteById(historyId);
        return new MessageResponse("History deleted successfully");
    }

    private void assertOwnership(ResumeHistory record, String ownerEmail) {
        String normalizedRecordEmail = record.getEmail() != null ? record.getEmail().trim().toLowerCase() : "";
        String normalizedOwnerEmail = ownerEmail != null ? ownerEmail.trim().toLowerCase() : "";
        if (normalizedOwnerEmail.isEmpty() || !normalizedRecordEmail.equals(normalizedOwnerEmail)) {
            throw new AccessDeniedException("You do not have permission to access this resource.");
        }
    }

    private AnalysisResponseDto parseResultJson(ResumeHistory record) {
        try {
            return objectMapper.readValue(record.getResultJson(), AnalysisResponseDto.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to parse history result JSON", e);
        }
    }
}
