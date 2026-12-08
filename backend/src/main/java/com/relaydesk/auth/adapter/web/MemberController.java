package com.relaydesk.auth.adapter.web;

import com.relaydesk.auth.adapter.web.dto.MeResponse;
import com.relaydesk.auth.application.service.MemberQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/members")
public class MemberController {
    private final MemberQueryService members;

    public MemberController(MemberQueryService members) {
        this.members = members;
    }

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        return MeResponse.from(members.getProfile(Long.parseLong(jwt.getSubject())));
    }
}
