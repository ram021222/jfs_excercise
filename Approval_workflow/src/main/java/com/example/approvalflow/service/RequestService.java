package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestActionDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ForbiddenOperationException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.ApprovalRequest.Decision;
import com.example.approvalflow.model.ApprovalRequest.DecisionActor;
import com.example.approvalflow.model.ApprovalRequest.HistoryEntry;
import com.example.approvalflow.model.ApprovalRequest.SlaInfo;
import com.example.approvalflow.model.ApprovalRequest.UserSnapshot;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class RequestService {

    private static final Map<RequestPriority, Long> SLA_HOURS_BY_PRIORITY = Map.of(
            RequestPriority.CRITICAL, 8L,
            RequestPriority.HIGH, 24L,
            RequestPriority.MEDIUM, 48L,
            RequestPriority.LOW, 72L
    );

    private final RequestRepository requestRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final RequestNumberService requestNumberService;
    private final MongoTemplate mongoTemplate;

    public RequestService(RequestRepository requestRepository,
                          UserRepository userRepository,
                          UserService userService,
                          RequestNumberService requestNumberService,
                          MongoTemplate mongoTemplate) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.requestNumberService = requestNumberService;
        this.mongoTemplate = mongoTemplate;
    }

    public RequestResponseDto create(CreateRequestDto dto) {
        User creator = userService.requireActiveUser(dto.createdByUserId(), "Creator");
        Instant now = Instant.now();

        ApprovalRequest request = new ApprovalRequest();
        request.setRequestNo(requestNumberService.next());
        request.setTitle(dto.title().trim());
        request.setDescription(dto.description().trim());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new UserSnapshot(creator.getId(), creator.getName()));
        request.setArchived(false);
        request.setDeleted(false);
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(0);
        request.getHistory().add(new HistoryEntry(
                "CREATED", null, RequestStatus.DRAFT, toActor(creator), null, now));

        ApprovalRequest saved = requestRepository.save(request);
        adjustActiveRequestCount(creator, 1, now);
        return toDto(saved);
    }

    public Page<RequestResponseDto> list(RequestStatus status,
                                         RequestCategory category,
                                         RequestPriority priority,
                                         Boolean archived,
                                         int page,
                                         int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        List<Criteria> filters = new ArrayList<>();
        filters.add(Criteria.where("deleted").is(false));
        filters.add(Criteria.where("requestNo").ne(null));

        if (status != null) {
            filters.add(Criteria.where("status").is(status));
        }
        if (category != null) {
            filters.add(Criteria.where("category").is(category));
        }
        if (priority != null) {
            filters.add(Criteria.where("priority").is(priority));
        }
        if (archived != null) {
            filters.add(Criteria.where("archived").is(archived));
        }

        Criteria combined = new Criteria().andOperator(filters);
        Query countQuery = new Query(combined);
        long total = mongoTemplate.count(countQuery, ApprovalRequest.class);

        Query pagedQuery = new Query(combined).with(pageable);
        List<RequestResponseDto> content = mongoTemplate.find(pagedQuery, ApprovalRequest.class)
                .stream()
                .map(this::toDto)
                .toList();

        return new PageImpl<>(content, pageable, total);
    }

    public RequestResponseDto getById(String id) {
        return toDto(findActiveRequestEntity(id));
    }

    public List<RequestResponseDto> getByUserId(String userId) {
        userService.findUserEntity(userId);
        return requestRepository.findByCreatedByUserIdAndDeletedFalse(userId)
                .stream()
                .filter(req -> req.getRequestNo() != null)
                .map(this::toDto)
                .toList();
    }

    public RequestResponseDto submit(String id, SubmitRequestDto dto) {
        ApprovalRequest request = findActiveRequestEntity(id);
        if (request.getStatus() != RequestStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT requests can be submitted");
        }

        User creator = userService.requireActiveUser(request.getCreatedBy().getUserId(), "Creator");
        User reviewer = resolveReviewerForSubmission(
                dto != null ? dto.reviewerUserId() : null,
                creator.getId()
        );

        Instant now = Instant.now();
        long slaHours = SLA_HOURS_BY_PRIORITY.getOrDefault(request.getPriority(), 48L);

        request.setStatus(RequestStatus.PENDING);
        request.setAssignedReviewer(new UserSnapshot(reviewer.getId(), reviewer.getName()));
        request.setSubmittedAt(now);
        request.setSla(new SlaInfo(now.plus(slaHours, ChronoUnit.HOURS), false, null));
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new HistoryEntry(
                "SUBMITTED",
                RequestStatus.DRAFT,
                RequestStatus.PENDING,
                toActor(creator),
                dto != null ? dto.remarks() : null,
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public RequestResponseDto approve(String id, RequestDecisionDto dto) {
        return decide(id, dto, true);
    }

    public RequestResponseDto reject(String id, RequestDecisionDto dto) {
        return decide(id, dto, false);
    }

    public RequestResponseDto escalate(String id, RequestActionDto dto) {
        ApprovalRequest request = findActiveRequestEntity(id);
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING requests can be escalated");
        }

        Instant now = Instant.now();
        DecisionActor actor = resolveOptionalActor(dto != null ? dto.actorUserId() : null);

        request.setStatus(RequestStatus.ESCALATED);
        request.setEscalatedAt(now);
        if (request.getSla() != null) {
            request.getSla().setBreached(true);
            request.getSla().setBreachedAt(now);
        }
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new HistoryEntry(
                "ESCALATED",
                RequestStatus.PENDING,
                RequestStatus.ESCALATED,
                actor,
                dto != null ? dto.remarks() : "SLA breached",
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public RequestResponseDto close(String id, RequestActionDto dto) {
        ApprovalRequest request = findActiveRequestEntity(id);
        RequestStatus previousStatus = request.getStatus();
        if (previousStatus != RequestStatus.APPROVED && previousStatus != RequestStatus.REJECTED) {
            throw new BadRequestException("Only APPROVED or REJECTED requests can be closed");
        }

        Instant now = Instant.now();
        DecisionActor actor = resolveOptionalActor(dto != null ? dto.actorUserId() : null);

        request.setStatus(RequestStatus.CLOSED);
        request.setClosedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new HistoryEntry(
                "CLOSED",
                previousStatus,
                RequestStatus.CLOSED,
                actor,
                dto != null ? dto.remarks() : null,
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public RequestResponseDto archive(String id, RequestActionDto dto) {
        ApprovalRequest request = findActiveRequestEntity(id);
        if (request.getStatus() != RequestStatus.CLOSED) {
            throw new BadRequestException("Only CLOSED requests can be archived");
        }
        if (request.isArchived()) {
            throw new BadRequestException("Request is already archived");
        }

        Instant now = Instant.now();
        DecisionActor actor = resolveOptionalActor(dto != null ? dto.actorUserId() : null);

        request.setArchived(true);
        request.setArchivedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new HistoryEntry(
                "ARCHIVED",
                RequestStatus.CLOSED,
                RequestStatus.CLOSED,
                actor,
                dto != null ? dto.remarks() : null,
                now
        ));

        return toDto(requestRepository.save(request));
    }

    public RequestResponseDto softDelete(String id, RequestActionDto dto) {
        ApprovalRequest request = findActiveRequestEntity(id);
        RequestStatus previousStatus = request.getStatus();
        Instant now = Instant.now();
        DecisionActor actor = resolveOptionalActor(dto != null ? dto.actorUserId() : null);

        request.setDeleted(true);
        request.setDeletedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new HistoryEntry(
                "DELETED",
                previousStatus,
                previousStatus,
                actor,
                dto != null ? dto.remarks() : null,
                now
        ));

        ApprovalRequest saved = requestRepository.save(request);
        if (isActiveLifecycleStatus(previousStatus) && request.getCreatedBy() != null) {
            userRepository.findById(request.getCreatedBy().getUserId())
                    .ifPresent(creator -> adjustActiveRequestCount(creator, -1, now));
        }
        return toDto(saved);
    }

    private RequestResponseDto decide(String id, RequestDecisionDto dto, boolean approve) {
        ApprovalRequest request = findActiveRequestEntity(id);
        RequestStatus previousStatus = request.getStatus();
        if (previousStatus != RequestStatus.PENDING && previousStatus != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only PENDING or ESCALATED requests can be decided");
        }

        User reviewer = userService.requireActiveUser(dto.reviewerUserId(), "Reviewer");
        if (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN) {
            throw new ForbiddenOperationException("Only REVIEWER or ADMIN users can approve or reject requests");
        }
        if (request.getCreatedBy() != null && reviewer.getId().equals(request.getCreatedBy().getUserId())) {
            throw new ForbiddenOperationException("Creator cannot approve or reject their own request");
        }
        if (!approve && (dto.reason() == null || dto.reason().isBlank())) {
            throw new BadRequestException("Rejection reason is required");
        }

        Instant now = Instant.now();
        RequestStatus targetStatus = approve ? RequestStatus.APPROVED : RequestStatus.REJECTED;
        String outcome = approve ? "APPROVED" : "REJECTED";
        DecisionActor actor = toActor(reviewer);

        request.setStatus(targetStatus);
        request.setDecision(new Decision(outcome, actor, dto.reason(), now));
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(new HistoryEntry(
                outcome,
                previousStatus,
                targetStatus,
                actor,
                dto.reason(),
                now
        ));

        ApprovalRequest saved = requestRepository.save(request);
        if (request.getCreatedBy() != null) {
            userRepository.findById(request.getCreatedBy().getUserId())
                    .ifPresent(creator -> adjustActiveRequestCount(creator, -1, now));
        }
        return toDto(saved);
    }

    private User resolveReviewerForSubmission(String reviewerUserId, String creatorId) {
        if (reviewerUserId != null && !reviewerUserId.isBlank()) {
            User reviewer = userService.requireActiveUser(reviewerUserId, "Reviewer");
            if (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN) {
                throw new ForbiddenOperationException("Assigned user must have REVIEWER or ADMIN role");
            }
            if (reviewer.getId().equals(creatorId)) {
                throw new BadRequestException("Creator cannot be assigned as their own reviewer");
            }
            return reviewer;
        }

        return userRepository.findByRoleAndActiveTrue(Role.REVIEWER).stream()
                .filter(u -> !u.getId().equals(creatorId))
                .findFirst()
                .or(() -> userRepository.findByRoleAndActiveTrue(Role.ADMIN).stream()
                        .filter(u -> !u.getId().equals(creatorId))
                        .findFirst())
                .orElseThrow(() -> new BadRequestException("No active reviewer available"));
    }

    private DecisionActor resolveOptionalActor(String actorUserId) {
        if (actorUserId == null || actorUserId.isBlank()) {
            return new DecisionActor(null, "System", "SYSTEM");
        }
        User actor = userService.requireActiveUser(actorUserId, "Actor");
        return toActor(actor);
    }

    private ApprovalRequest findActiveRequestEntity(String id) {
        return requestRepository.findByIdAndDeletedFalse(id)
                .filter(req -> req.getRequestNo() != null)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found: " + id));
    }

    private void adjustActiveRequestCount(User user, int delta, Instant now) {
        int nextCount = Math.max(0, user.getActiveRequestCount() + delta);
        user.setActiveRequestCount(nextCount);
        user.setUpdatedAt(now);
        userRepository.save(user);
    }

    private boolean isActiveLifecycleStatus(RequestStatus status) {
        return status == RequestStatus.DRAFT
                || status == RequestStatus.PENDING
                || status == RequestStatus.ESCALATED;
    }

    private DecisionActor toActor(User user) {
        return new DecisionActor(
                user.getId(),
                user.getName(),
                user.getRole() != null ? user.getRole().name() : null
        );
    }

    public RequestResponseDto toDto(ApprovalRequest request) {
        return new RequestResponseDto(
                request.getId(),
                request.getRequestNo(),
                request.getTitle(),
                request.getDescription(),
                request.getCategory(),
                request.getPriority(),
                request.getStatus(),
                request.getCreatedBy(),
                request.getAssignedReviewer(),
                request.getSubmittedAt(),
                request.getSla(),
                request.getEscalatedAt(),
                request.getDecision(),
                request.getClosedAt(),
                request.isArchived(),
                request.getArchivedAt(),
                request.getHistory(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.getVersion()
        );
    }
}
