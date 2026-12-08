package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.ChangeMemberRoleCommand;
import com.relaydesk.auth.domain.member.MemberRole;
import jakarta.validation.constraints.NotNull;

public record ChangeRoleRequest(@NotNull MemberRole role) {
    public ChangeMemberRoleCommand toCommand(long changedBy, long memberId) {
        return new ChangeMemberRoleCommand(changedBy, memberId, role);
    }
}
