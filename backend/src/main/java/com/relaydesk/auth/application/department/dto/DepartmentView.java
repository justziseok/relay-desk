package com.relaydesk.auth.application.department.dto;

import java.time.Instant;

/** memberCount는 ACTIVE 회원 수입니다. */
public record DepartmentView(long id, String name, long memberCount, Instant createdAt) {
}
