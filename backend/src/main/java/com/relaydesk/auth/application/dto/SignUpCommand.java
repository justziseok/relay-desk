package com.relaydesk.auth.application.dto;

public record SignUpCommand(String email, String password, String name, long departmentId) {
    @Override
    public String toString() {
        return "SignUpCommand[email=" + email + ", name=" + name + ", departmentId=" + departmentId + "]";
    }
}
