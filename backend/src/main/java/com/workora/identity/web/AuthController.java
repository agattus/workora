package com.workora.identity.web;

import com.workora.common.api.ApiResponse;
import com.workora.identity.dto.AuthDtos;
import com.workora.identity.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/bootstrap-status")
    public ApiResponse<AuthDtos.BootstrapStatus> bootstrapStatus() {
        return ApiResponse.ok(authService.bootstrapStatus());
    }

    @PostMapping("/bootstrap")
    public ApiResponse<AuthDtos.TokenResponse> bootstrap(
            @Valid @RequestBody AuthDtos.BootstrapRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response
    ) {
        return ApiResponse.ok(authService.bootstrap(request, httpRequest, response));
    }

    @PostMapping("/login")
    public ApiResponse<AuthDtos.TokenResponse> login(
            @Valid @RequestBody AuthDtos.LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response
    ) {
        return ApiResponse.ok(authService.login(request, httpRequest, response));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthDtos.TokenResponse> refresh(HttpServletRequest request, HttpServletResponse response) {
        return ApiResponse.ok(authService.refresh(request, response));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(request, response);
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    public ApiResponse<AuthDtos.SessionUser> me() {
        return ApiResponse.ok(authService.me());
    }

    @PostMapping("/switch-tenant")
    public ApiResponse<AuthDtos.TokenResponse> switchTenant(
            @Valid @RequestBody AuthDtos.SwitchTenantRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response
    ) {
        return ApiResponse.ok(authService.switchTenant(request.tenantId(), httpRequest, response));
    }

    @PostMapping("/password-reset/request")
    public ApiResponse<AuthDtos.LinkResponse> requestReset(@Valid @RequestBody AuthDtos.PasswordResetRequest request) {
        return ApiResponse.ok(authService.requestPasswordReset(request));
    }

    @PostMapping("/password-reset/confirm")
    public ApiResponse<Void> confirmReset(@Valid @RequestBody AuthDtos.PasswordResetConfirmRequest request) {
        authService.confirmPasswordReset(request);
        return ApiResponse.ok(null);
    }
}
