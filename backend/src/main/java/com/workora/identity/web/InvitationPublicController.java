package com.workora.identity.web;

import com.workora.common.api.ApiResponse;
import com.workora.identity.dto.AuthDtos;
import com.workora.identity.dto.MemberDtos;
import com.workora.identity.service.InvitationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/invitations")
public class InvitationPublicController {

    private final InvitationService invitationService;

    public InvitationPublicController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @GetMapping("/preview")
    public ApiResponse<MemberDtos.InvitationPreview> preview(@RequestParam String token) {
        return ApiResponse.ok(invitationService.preview(token));
    }

    @PostMapping("/accept")
    public ApiResponse<AuthDtos.TokenResponse> accept(
            @Valid @RequestBody MemberDtos.AcceptInvitationRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response
    ) {
        return ApiResponse.ok(invitationService.accept(request, httpRequest, response));
    }
}
