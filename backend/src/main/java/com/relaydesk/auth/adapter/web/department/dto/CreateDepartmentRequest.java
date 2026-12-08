package com.relaydesk.auth.adapter.web.department.dto;

import com.relaydesk.auth.application.department.dto.CreateDepartmentCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateDepartmentRequest(@NotBlank @Size(max = 50) String name) {
    public CreateDepartmentCommand toCommand() {
        return new CreateDepartmentCommand(name);
    }
}
