package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.ChangeMemberDepartmentCommand;
import jakarta.validation.constraints.NotNull;

public record ChangeDepartmentRequest(@NotNull Long departmentId) {
    public ChangeMemberDepartmentCommand toCommand(long memberId) {
        return new ChangeMemberDepartmentCommand(memberId, departmentId);
    }
}
