package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.MemberProfile;
import com.relaydesk.auth.domain.member.MemberRole;

public record MeResponse(long id, String email, String name, MemberRole role, DepartmentSummary department) {
    public static MeResponse from(MemberProfile profile) {
        return new MeResponse(profile.id(), profile.email(), profile.name(), profile.role(),
                new DepartmentSummary(profile.departmentId(), profile.departmentName()));
    }

    public record DepartmentSummary(long id, String name) {
    }
}
