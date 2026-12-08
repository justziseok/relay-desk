package com.relaydesk.auth.application.dto;

import com.relaydesk.auth.domain.member.AdminScope;
import com.relaydesk.auth.domain.member.SignUpDecision;

public record ReviewSignUpCommand(AdminScope scope, long memberId, SignUpDecision decision) {
}
