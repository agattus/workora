package com.workora.identity.web;

import com.workora.common.api.ApiResponse;
import com.workora.identity.dto.MemberDtos;
import com.workora.identity.service.InvitationService;
import com.workora.identity.service.MemberService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class MemberController {

    private final MemberService memberService;
    private final InvitationService invitationService;

    public MemberController(MemberService memberService, InvitationService invitationService) {
        this.memberService = memberService;
        this.invitationService = invitationService;
    }

    @GetMapping("/members")
    @PreAuthorize("hasAuthority('members:read')")
    public ApiResponse<List<MemberDtos.MemberResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q
    ) {
        Page<MemberDtos.MemberResponse> result = memberService.list(page, Math.min(size, 100), q);
        return ApiResponse.ok(result.getContent(), memberService.meta(result));
    }

    @PatchMapping("/members/{membershipId}")
    @PreAuthorize("hasAuthority('members:manage')")
    public ApiResponse<MemberDtos.MemberResponse> update(
            @PathVariable UUID membershipId,
            @RequestBody MemberDtos.UpdateMemberRequest request
    ) {
        return ApiResponse.ok(memberService.update(membershipId, request));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('members:read')")
    public ApiResponse<List<MemberDtos.RoleResponse>> roles() {
        return ApiResponse.ok(memberService.roles());
    }

    @GetMapping("/invitations")
    @PreAuthorize("hasAuthority('members:manage')")
    public ApiResponse<List<MemberDtos.InvitationResponse>> invitations() {
        return ApiResponse.ok(invitationService.list());
    }

    @PostMapping("/invitations")
    @PreAuthorize("hasAuthority('members:manage')")
    public ApiResponse<MemberDtos.InvitationResponse> invite(@Valid @RequestBody MemberDtos.InviteRequest request) {
        return ApiResponse.ok(invitationService.invite(request));
    }

    @PostMapping("/invitations/{invitationId}/revoke")
    @PreAuthorize("hasAuthority('members:manage')")
    public ApiResponse<Void> revoke(@PathVariable UUID invitationId) {
        invitationService.revoke(invitationId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/invitations/{invitationId}/resend")
    @PreAuthorize("hasAuthority('members:manage')")
    public ApiResponse<MemberDtos.InvitationResponse> resend(@PathVariable UUID invitationId) {
        return ApiResponse.ok(invitationService.resend(invitationId));
    }
}
