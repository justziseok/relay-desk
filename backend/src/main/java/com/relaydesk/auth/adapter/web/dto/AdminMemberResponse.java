package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.MemberView;
import com.relaydesk.auth.domain.member.MemberRole;
import com.relaydesk.auth.domain.member.MemberStatus;
import java.time.Instant;

public record AdminMemberResponse(
        long id, String email, String name, MemberRole role, MemberStatus status, long departmentId,
        Instant createdAt, Instant approvedAt, Instant rejectedAt) {
    public static AdminMemberResponse from(MemberView view) {
        return new AdminMemberResponse(view.id(), view.email(), view.name(), view.role(), view.status(),
                view.departmentId(), view.createdAt(), view.approvedAt(), view.rejectedAt());
    }
}
