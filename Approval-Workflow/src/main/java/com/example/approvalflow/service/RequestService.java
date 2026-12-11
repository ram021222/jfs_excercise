package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class RequestService {
    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final RequestNumberService requestNumberService;

    public RequestService(RequestRepository requestRepository, UserRepository userRepository,
                          RequestNumberService requestNumberService) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.requestNumberService = requestNumberService;
    }

    public ApprovalRequest create(CreateRequestDto dto) {
        User creator = userRepository.findById(dto.createdByUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Creator not found"));
        if (!creator.isActive()) {
            throw new BadRequestException("Creator is inactive");
        }

        String requestNo;
        do {
            requestNo = requestNumberService.next();
        } while (requestRepository.existsByRequestNo(requestNo));

        Instant now = Instant.now();
        ApprovalRequest request = new ApprovalRequest();
        request.setRequestNo(requestNo);
        request.setTitle(dto.title());
        request.setDescription(dto.description());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(0);
        request.setHistory(List.of(new ApprovalRequest.HistoryEntry(
                "CREATED", null, RequestStatus.DRAFT,
                new ApprovalRequest.DecisionActor(creator.getId(), creator.getName(), creator.getRole().name()),
                null, now)));
        ApprovalRequest saved = requestRepository.save(request);
        creator.setActiveRequestCount(creator.getActiveRequestCount() + 1);
        creator.setUpdatedAt(now);
        creator.setVersion(creator.getVersion() + 1);
        userRepository.save(creator);
        return saved;
    }

    public Page<RequestResponseDto> list(RequestStatus status, Pageable pageable) {
        Page<ApprovalRequest> page = status == null
                ? requestRepository.findByDeletedFalse(pageable)
                : requestRepository.findByStatusAndDeletedFalse(status, pageable);
        return page.map(this::toDto);
    }

    public ApprovalRequest findById(String id) {
        ApprovalRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
        if (request.isDeleted()) {
            throw new ResourceNotFoundException("Request not found");
        }
        return request;
    }

    public List<ApprovalRequest> findByUser(String userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found");
        }
        return requestRepository.findByCreatedByUserIdAndDeletedFalse(userId);
    }

    public ApprovalRequest submit(String id) {
        ApprovalRequest request = findById(id);
        if (request.getStatus() != RequestStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT requests can be submitted");
        }
        User reviewer = userRepository.findByRoleAndActive(Role.REVIEWER, true).stream()
                .findFirst()
                .orElseThrow(() -> new BadRequestException("No active reviewer is available"));

        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        request.setStatus(RequestStatus.PENDING);
        request.setSubmittedAt(now);
        request.setAssignedReviewer(new ApprovalRequest.UserSnapshot(reviewer.getId(), reviewer.getName()));
        request.setSla(new ApprovalRequest.SlaInfo(now.plus(3, ChronoUnit.DAYS), false, null));
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        addHistory(request, "SUBMITTED", from, RequestStatus.PENDING,
                actorForCreator(request), null, now);
        return requestRepository.save(request);
    }

    public ApprovalRequest approve(String id, RequestDecisionDto dto) {
        return decide(id, dto, true);
    }

    public ApprovalRequest reject(String id, RequestDecisionDto dto) {
        return decide(id, dto, false);
    }

    private ApprovalRequest decide(String id, RequestDecisionDto dto, boolean approve) {
        ApprovalRequest request = findById(id);
        User reviewer = userRepository.findById(dto.reviewerUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Reviewer not found"));
        if (!reviewer.isActive()) {
            throw new BadRequestException("Reviewer is inactive");
        }
        if (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN) {
            throw new BadRequestException("Only reviewers or admins can make decisions");
        }
        if (request.getStatus() != RequestStatus.PENDING && request.getStatus() != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only PENDING or ESCALATED requests can be decided");
        }

        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        RequestStatus to = approve ? RequestStatus.APPROVED : RequestStatus.REJECTED;
        ApprovalRequest.DecisionActor actor =
                new ApprovalRequest.DecisionActor(reviewer.getId(), reviewer.getName(), reviewer.getRole().name());
        ApprovalRequest.Decision decision = new ApprovalRequest.Decision();
        decision.setOutcome(to.name());
        decision.setBy(actor);
        decision.setReason(dto.reason());
        decision.setAt(now);
        request.setDecision(decision);
        request.setStatus(to);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        addHistory(request, to.name(), from, to, actor, dto.reason(), now);
        return requestRepository.save(request);
    }

    public ApprovalRequest escalate(String id) {
        ApprovalRequest request = findById(id);
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING requests can be escalated");
        }
        if (request.getSla() == null || request.getSla().getDueAt() == null
                || !Instant.now().isAfter(request.getSla().getDueAt())) {
            throw new BadRequestException("SLA is not breached");
        }

        Instant now = Instant.now();
        request.setStatus(RequestStatus.ESCALATED);
        request.setEscalatedAt(now);
        request.getSla().setBreached(true);
        request.getSla().setBreachedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        addHistory(request, "ESCALATED", RequestStatus.PENDING, RequestStatus.ESCALATED,
                new ApprovalRequest.DecisionActor(null, "System", "SYSTEM"), "SLA breached", now);
        return requestRepository.save(request);
    }

    public ApprovalRequest close(String id) {
        ApprovalRequest request = findById(id);
        if (request.getStatus() != RequestStatus.APPROVED) {
            throw new BadRequestException("Only APPROVED requests can be closed");
        }
        Instant now = Instant.now();
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        addHistory(request, "CLOSED", RequestStatus.APPROVED, RequestStatus.CLOSED,
                new ApprovalRequest.DecisionActor(null, "System", "SYSTEM"), null, now);
        return requestRepository.save(request);
    }

    public ApprovalRequest archive(String id) {
        ApprovalRequest request = findById(id);
        Instant now = Instant.now();
        request.setArchived(true);
        request.setArchivedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        addHistory(request, "ARCHIVED", request.getStatus(), request.getStatus(),
                new ApprovalRequest.DecisionActor(null, "System", "SYSTEM"), null, now);
        return requestRepository.save(request);
    }

    public void softDelete(String id) {
        ApprovalRequest request = findById(id);
        Instant now = Instant.now();
        request.setDeleted(true);
        request.setDeletedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        requestRepository.save(request);
    }

    public RequestResponseDto toDto(ApprovalRequest request) {
        return new RequestResponseDto(
                request.getId(), request.getRequestNo(), request.getTitle(), request.getDescription(),
                request.getCategory(), request.getPriority(), request.getStatus(),
                request.getCreatedBy(), request.getAssignedReviewer(), request.getSubmittedAt(),
                request.getSla(), request.getEscalatedAt(), request.getDecision(), request.getClosedAt(),
                request.isArchived(), request.getArchivedAt(), request.isDeleted(), request.getDeletedAt(),
                request.getHistory(), request.getCreatedAt(), request.getUpdatedAt(), request.getVersion()
        );
    }

    private ApprovalRequest.DecisionActor actorForCreator(ApprovalRequest request) {
        return new ApprovalRequest.DecisionActor(
                request.getCreatedBy().getUserId(), request.getCreatedBy().getName(), "USER");
    }

    private void addHistory(ApprovalRequest request, String action, RequestStatus from,
                            RequestStatus to, ApprovalRequest.DecisionActor actor,
                            String remarks, Instant at) {
        request.getHistory().add(new ApprovalRequest.HistoryEntry(action, from, to, actor, remarks, at));
    }
}
