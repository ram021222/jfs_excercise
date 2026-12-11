package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<UserResponseDto>>> list() {
        return ResponseEntity.ok(ApiResponse.success("Users retrieved", userService.findAll()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<UserResponseDto>> get(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success("User retrieved", userService.findById(id)));
    }

    @PatchMapping("/{id}/active")
    public ResponseEntity<ApiResponse<UserResponseDto>> setActive(
            @PathVariable String id,
            @RequestParam boolean active) {
        return ResponseEntity.ok(ApiResponse.success(
                active ? "User activated" : "User deactivated",
                userService.setActive(id, active)));
    }
}
