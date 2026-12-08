package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.SignUpResult;
import com.relaydesk.auth.domain.member.MemberStatus;

public record SignUpResponse(long memberId, MemberStatus status) {
    public static SignUpResponse from(SignUpResult result) {
        return new SignUpResponse(result.memberId(), result.status());
    }
}
