package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.SignUpCommand;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SignUpRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 50) String name,
        @NotNull @Positive Long departmentId) {
    public SignUpCommand toCommand() {
        return new SignUpCommand(email, password, name, departmentId);
    }

    @Override
    public String toString() {
        return "SignUpRequest[email=" + email + ", name=" + name + ", departmentId=" + departmentId + "]";
    }
}
