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
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import com.example.approvalflow.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    @Mock
    private RequestRepository requestRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RequestNumberService requestNumberService;
    @Mock
    private MongoTemplate mongoTemplate;

    private UserService userService;
    private RequestService requestService;

    private User creator;
    private User reviewer;
    private User inactiveUser;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository);
        requestService = new RequestService(
                requestRepository, userRepository, userService, requestNumberService, mongoTemplate);

        creator = new User();
        creator.setId("6744b0a1f1a2b3c4d5e6f004");
        creator.setName("Asha Nair");
        creator.setEmail("asha@approvalflow.test");
        creator.setRole(Role.USER);
        creator.setActive(true);
        creator.setActiveRequestCount(1);

        reviewer = new User();
        reviewer.setId("6744b0a1f1a2b3c4d5e6f002");
        reviewer.setName("Ravi Kumar");
        reviewer.setEmail("ravi.reviewer@approvalflow.test");
        reviewer.setRole(Role.REVIEWER);
        reviewer.setActive(true);

        inactiveUser = new User();
        inactiveUser.setId("6744b0a1f1a2b3c4d5e6f007");
        inactiveUser.setName("Suresh Babu");
        inactiveUser.setEmail("suresh@approvalflow.test");
        inactiveUser.setRole(Role.USER);
        inactiveUser.setActive(false);
    }

    @Test
    void fullWorkflowLifecycleDraftToArchived() {
        when(userRepository.findById(creator.getId())).thenReturn(Optional.of(creator));
        when(userRepository.findById(reviewer.getId())).thenReturn(Optional.of(reviewer));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestNumberService.next()).thenReturn("REQ-2026-000014");

        final ApprovalRequest[] stored = new ApprovalRequest[1];
        when(requestRepository.save(any(ApprovalRequest.class))).thenAnswer(inv -> {
            ApprovalRequest req = inv.getArgument(0);
            if (req.getId() == null) {
                req.setId("6744c0a1f1a2b3c4d5e6f799");
            }
            stored[0] = req;
            return req;
        });
        when(requestRepository.findByIdAndDeletedFalse("6744c0a1f1a2b3c4d5e6f799"))
                .thenAnswer(inv -> Optional.ofNullable(stored[0]).filter(r -> !r.isDeleted()));

        RequestResponseDto created = requestService.create(new CreateRequestDto(
                "New monitor for design team",
                "A 27-inch monitor for the design workstation.",
                RequestCategory.IT,
                RequestPriority.MEDIUM,
                creator.getId()
        ));
        assertEquals("REQ-2026-000014", created.requestNo());
        assertEquals(RequestStatus.DRAFT, created.status());
        assertEquals(2, creator.getActiveRequestCount());

        RequestResponseDto submitted = requestService.submit(
                created.id(), new SubmitRequestDto(reviewer.getId(), "Please review"));
        assertEquals(RequestStatus.PENDING, submitted.status());
        assertNotNull(submitted.sla());
        assertEquals(reviewer.getId(), submitted.assignedReviewer().getUserId());

        RequestResponseDto escalated = requestService.escalate(created.id(), new RequestActionDto(null, "SLA breached"));
        assertEquals(RequestStatus.ESCALATED, escalated.status());
        assertTrue(escalated.sla().isBreached());

        RequestResponseDto approved = requestService.approve(
                created.id(), new RequestDecisionDto(reviewer.getId(), "Approved within Q4 budget"));
        assertEquals(RequestStatus.APPROVED, approved.status());
        assertEquals("APPROVED", approved.decision().getOutcome());
        assertEquals(1, creator.getActiveRequestCount());

        RequestResponseDto closed = requestService.close(created.id(), null);
        assertEquals(RequestStatus.CLOSED, closed.status());

        RequestResponseDto archived = requestService.archive(created.id(), null);
        assertTrue(archived.archived());
        assertEquals(6, archived.history().size());
    }

    @Test
    void createRejectsInactiveAndMissingCreator() {
        when(userRepository.findById(inactiveUser.getId())).thenReturn(Optional.of(inactiveUser));
        when(userRepository.findById("unknown")).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class, () -> requestService.create(new CreateRequestDto(
                "Title", "Description", RequestCategory.IT, RequestPriority.LOW, inactiveUser.getId())));

        assertThrows(ResourceNotFoundException.class, () -> requestService.create(new CreateRequestDto(
                "Title", "Description", RequestCategory.IT, RequestPriority.LOW, "unknown")));
    }

    @Test
    void approveRejectsNonReviewerAndInvalidSourceState() {
        ApprovalRequest req = new ApprovalRequest();
        req.setId("req-1");
        req.setRequestNo("REQ-2026-000015");
        req.setStatus(RequestStatus.PENDING);
        req.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));

        User regularUser = new User();
        regularUser.setId("6744b0a1f1a2b3c4d5e6f005");
        regularUser.setName("Karthik Raj");
        regularUser.setEmail("karthik@approvalflow.test");
        regularUser.setRole(Role.USER);
        regularUser.setActive(true);

        when(requestRepository.findByIdAndDeletedFalse("req-1")).thenReturn(Optional.of(req));
        when(userRepository.findById(regularUser.getId())).thenReturn(Optional.of(regularUser));

        assertThrows(ForbiddenOperationException.class, () ->
                requestService.approve("req-1", new RequestDecisionDto(regularUser.getId(), "Trying to approve")));

        req.setStatus(RequestStatus.DRAFT);
        assertThrows(BadRequestException.class, () ->
                requestService.approve("req-1", new RequestDecisionDto(reviewer.getId(), "Cannot approve draft")));
    }

    @Test
    void rejectRequiresReason() {
        ApprovalRequest req = new ApprovalRequest();
        req.setId("req-2");
        req.setRequestNo("REQ-2026-000016");
        req.setStatus(RequestStatus.PENDING);
        req.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));

        when(requestRepository.findByIdAndDeletedFalse("req-2")).thenReturn(Optional.of(req));
        when(userRepository.findById(reviewer.getId())).thenReturn(Optional.of(reviewer));

        assertThrows(BadRequestException.class, () ->
                requestService.reject("req-2", new RequestDecisionDto(reviewer.getId(), "   ")));
    }
}
