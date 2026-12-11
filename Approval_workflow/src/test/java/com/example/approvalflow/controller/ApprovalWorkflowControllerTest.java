package com.example.approvalflow.controller;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ForbiddenOperationException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest.UserSnapshot;
import com.example.approvalflow.service.RequestService;
import com.example.approvalflow.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({UserController.class, RequestController.class})
class ApprovalWorkflowControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private RequestService requestService;

    @Test
    void listUsersReturnsApiResponseWithoutPasswordHash() throws Exception {
        UserResponseDto asha = new UserResponseDto(
                "6744b0a1f1a2b3c4d5e6f004", "Asha Nair", "asha@approvalflow.test", Role.USER, true, 1);
        when(userService.listUsers()).thenReturn(List.of(asha));

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].name").value("Asha Nair"))
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist());
    }

    @Test
    void updateUserActiveReturnsUpdatedDto() throws Exception {
        UserResponseDto updated = new UserResponseDto(
                "6744b0a1f1a2b3c4d5e6f004", "Asha Nair", "asha@approvalflow.test", Role.USER, false, 1);
        when(userService.updateActiveStatus("6744b0a1f1a2b3c4d5e6f004", false)).thenReturn(updated);

        mockMvc.perform(patch("/api/users/6744b0a1f1a2b3c4d5e6f004/active")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.active").value(false));
    }

    @Test
    void createRequestReturns201AndDraftStatus() throws Exception {
        CreateRequestDto dto = new CreateRequestDto(
                "New monitor for design team",
                "A 27-inch monitor for the design workstation.",
                RequestCategory.IT,
                RequestPriority.MEDIUM,
                "6744b0a1f1a2b3c4d5e6f004"
        );
        RequestResponseDto responseDto = new RequestResponseDto(
                "6744c0a1f1a2b3c4d5e6f799",
                "REQ-2026-000014",
                dto.title(),
                dto.description(),
                dto.category(),
                dto.priority(),
                RequestStatus.DRAFT,
                new UserSnapshot("6744b0a1f1a2b3c4d5e6f004", "Asha Nair"),
                null, null, null, null, null, null, false, null, List.of(),
                Instant.now(), Instant.now(), 0
        );

        when(requestService.create(any(CreateRequestDto.class))).thenReturn(responseDto);

        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.requestNo").value("REQ-2026-000014"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }

    @Test
    void createRequestValidationFailureReturnsFieldErrors() throws Exception {
        String invalidBody = """
                {
                  "title": "",
                  "description": "Valid description",
                  "category": "IT",
                  "priority": "MEDIUM",
                  "createdByUserId": "6744b0a1f1a2b3c4d5e6f004"
                }
                """;

        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.title").exists());
    }

    @Test
    void invalidEnumValueReturns400ApiError() throws Exception {
        String invalidEnum = """
                {
                  "title": "Monitor",
                  "description": "Valid description",
                  "category": "INVALID_CAT",
                  "priority": "MEDIUM",
                  "createdByUserId": "6744b0a1f1a2b3c4d5e6f004"
                }
                """;

        mockMvc.perform(post("/api/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidEnum))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void missingResourceReturns404() throws Exception {
        when(requestService.getById("nonexistent"))
                .thenThrow(new ResourceNotFoundException("Request not found: nonexistent"));

        mockMvc.perform(get("/api/requests/nonexistent"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/requests/nonexistent"));
    }

    @Test
    void forbiddenApprovalReturns403AndBadStateReturns400() throws Exception {
        when(requestService.approve(eq("req-1"), any(RequestDecisionDto.class)))
                .thenThrow(new ForbiddenOperationException("Only REVIEWER or ADMIN users can approve or reject requests"));

        mockMvc.perform(post("/api/requests/req-1/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewerUserId\":\"6744b0a1f1a2b3c4d5e6f005\",\"reason\":\"ok\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));

        when(requestService.approve(eq("req-2"), any(RequestDecisionDto.class)))
                .thenThrow(new BadRequestException("Only PENDING or ESCALATED requests can be decided"));

        mockMvc.perform(post("/api/requests/req-2/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewerUserId\":\"6744b0a1f1a2b3c4d5e6f002\",\"reason\":\"ok\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void listRequestsReturnsPagedResponse() throws Exception {
        when(requestService.list(null, null, null, null, 0, 20))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content").isArray());
    }
}
