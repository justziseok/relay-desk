package com.relaydesk.auth.application.dto;

import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRole;
import com.relaydesk.auth.domain.member.MemberStatus;
import java.time.Instant;

public record MemberView(
        long id, String email, String name, MemberRole role, MemberStatus status, long departmentId,
        Instant createdAt, Instant approvedAt, Instant rejectedAt) {
    public static MemberView from(Member member) {
        return new MemberView(member.getId(), member.getEmail(), member.getName(), member.getRole(),
                member.getStatus(), member.getDepartmentId(), member.getCreatedAt(), member.getApprovedAt(),
                member.getRejectedAt());
    }
}
