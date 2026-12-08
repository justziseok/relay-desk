package com.relaydesk.auth.domain;

import com.relaydesk.common.error.ErrorCode;
import com.relaydesk.common.error.ErrorKind;

public enum AuthError implements ErrorCode {
    EMAIL_TAKEN(ErrorKind.CONFLICT),
    DEPARTMENT_NOT_FOUND(ErrorKind.NOT_FOUND),
    DEPARTMENT_NAME_TAKEN(ErrorKind.CONFLICT),
    INVALID_CREDENTIALS(ErrorKind.UNAUTHORIZED),
    REFRESH_TOKEN_INVALID(ErrorKind.UNAUTHORIZED),
    MEMBER_NOT_APPROVED(ErrorKind.FORBIDDEN),
    MEMBER_REJECTED(ErrorKind.FORBIDDEN),
    MEMBER_NOT_FOUND(ErrorKind.NOT_FOUND),
    MEMBER_NOT_PENDING(ErrorKind.CONFLICT),
    DEPARTMENT_ACCESS_DENIED(ErrorKind.FORBIDDEN),
    CANNOT_CHANGE_OWN_ROLE(ErrorKind.CONFLICT);

    private final ErrorKind kind;

    AuthError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
