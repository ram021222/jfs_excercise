package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.service.RequestService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/requests")
public class RequestController {
    private final RequestService requestService;

    public RequestController(RequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RequestResponseDto>> create(
            @Valid @RequestBody CreateRequestDto dto) {
        ApprovalRequest saved = requestService.create(dto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Request created", requestService.toDto(saved)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<RequestResponseDto>>> list(
            @RequestParam(required = false) RequestStatus status,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                "Requests retrieved", requestService.list(status, pageable)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RequestResponseDto>> get(@PathVariable String id) {
        ApprovalRequest request = requestService.findById(id);
        return ResponseEntity.ok(ApiResponse.success("Request retrieved", requestService.toDto(request)));
    }

    @GetMapping("/by-user/{userId}")
    public ResponseEntity<ApiResponse<List<RequestResponseDto>>> byUser(@PathVariable String userId) {
        List<RequestResponseDto> requests = requestService.findByUser(userId).stream()
                .map(requestService::toDto)
                .toList();
        return ResponseEntity.ok(ApiResponse.success("Requests retrieved", requests));
    }

    @PostMapping("/{id}/submit")
    public ResponseEntity<ApiResponse<RequestResponseDto>> submit(@PathVariable String id) {
        ApprovalRequest request = requestService.submit(id);
        return ResponseEntity.ok(ApiResponse.success("Request submitted", requestService.toDto(request)));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<RequestResponseDto>> approve(
            @PathVariable String id,
            @Valid @RequestBody RequestDecisionDto dto) {
        ApprovalRequest request = requestService.approve(id, dto);
        return ResponseEntity.ok(ApiResponse.success("Request approved", requestService.toDto(request)));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<RequestResponseDto>> reject(
            @PathVariable String id,
            @Valid @RequestBody RequestDecisionDto dto) {
        ApprovalRequest request = requestService.reject(id, dto);
        return ResponseEntity.ok(ApiResponse.success("Request rejected", requestService.toDto(request)));
    }

    @PostMapping("/{id}/escalate")
    public ResponseEntity<ApiResponse<RequestResponseDto>> escalate(@PathVariable String id) {
        ApprovalRequest request = requestService.escalate(id);
        return ResponseEntity.ok(ApiResponse.success("Request escalated", requestService.toDto(request)));
    }

    @PostMapping("/{id}/close")
    public ResponseEntity<ApiResponse<RequestResponseDto>> close(@PathVariable String id) {
        ApprovalRequest request = requestService.close(id);
        return ResponseEntity.ok(ApiResponse.success("Request closed", requestService.toDto(request)));
    }

    @PostMapping("/{id}/archive")
    public ResponseEntity<ApiResponse<RequestResponseDto>> archive(@PathVariable String id) {
        ApprovalRequest request = requestService.archive(id);
        return ResponseEntity.ok(ApiResponse.success("Request archived", requestService.toDto(request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id) {
        requestService.softDelete(id);
        return ResponseEntity.ok(ApiResponse.success("Request deleted", null));
    }
}
