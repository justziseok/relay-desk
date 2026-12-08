package com.relaydesk.auth.adapter.web.department.dto;

import com.relaydesk.auth.application.department.dto.DepartmentOption;

public record DepartmentOptionResponse(long id, String name) {
    public static DepartmentOptionResponse from(DepartmentOption option) {
        return new DepartmentOptionResponse(option.id(), option.name());
    }
}
