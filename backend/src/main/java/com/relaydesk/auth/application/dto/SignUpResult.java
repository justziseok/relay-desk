package com.relaydesk.auth.application.dto;

import com.relaydesk.auth.domain.member.MemberStatus;

public record SignUpResult(long memberId, MemberStatus status) {
}
