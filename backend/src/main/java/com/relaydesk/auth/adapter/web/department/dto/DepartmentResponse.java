package com.relaydesk.auth.adapter.web.department.dto;

import com.relaydesk.auth.application.department.dto.DepartmentView;
import java.time.Instant;

public record DepartmentResponse(long id, String name, long memberCount, Instant createdAt) {
    public static DepartmentResponse from(DepartmentView view) {
        return new DepartmentResponse(view.id(), view.name(), view.memberCount(), view.createdAt());
    }
}
