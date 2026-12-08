package com.relaydesk.auth.application.dto;

import com.relaydesk.auth.domain.member.MemberRole;

public record ChangeMemberRoleCommand(long changedBy, long memberId, MemberRole role) {
}
