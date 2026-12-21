package com.workora.identity.web;

import com.workora.common.api.ApiResponse;
import com.workora.identity.dto.MemberDtos;
import com.workora.identity.service.MemberService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/search")
public class SearchController {

    private final MemberService memberService;

    public SearchController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('members:read')")
    public ApiResponse<List<SearchHit>> search(@RequestParam String q) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (query.length() < 2) {
            return ApiResponse.ok(List.of());
        }
        List<SearchHit> hits = memberService.list(0, 100).getContent().stream()
                .filter(member -> member.fullName().toLowerCase(Locale.ROOT).contains(query)
                        || member.email().toLowerCase(Locale.ROOT).contains(query))
                .map(member -> new SearchHit("member", member.membershipId().toString(), member.fullName(), member.email()))
                .toList();
        return ApiResponse.ok(hits);
    }

    public record SearchHit(String type, String id, String title, String subtitle) {
    }
}
