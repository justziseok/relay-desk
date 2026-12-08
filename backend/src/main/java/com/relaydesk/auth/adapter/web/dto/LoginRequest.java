package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.LoginCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record LoginRequest(@NotBlank String email, @NotNull String password) {
    public LoginCommand toCommand() {
        return new LoginCommand(email, password);
    }

    @Override
    public String toString() {
        return "LoginRequest[email=" + email + "]";
    }
}
