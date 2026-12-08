package com.relaydesk.auth.application.dto;

import com.relaydesk.auth.domain.member.MemberRole;

public record MemberProfile(long id, String email, String name, MemberRole role, long departmentId, String departmentName) {
}
