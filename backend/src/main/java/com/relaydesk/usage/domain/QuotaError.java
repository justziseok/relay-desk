package com.relaydesk.usage.domain;

import com.relaydesk.common.error.ErrorCode;
import com.relaydesk.common.error.ErrorKind;

public enum QuotaError implements ErrorCode {
    QUOTA_NOT_FOUND(ErrorKind.NOT_FOUND),
    QUOTA_EXCEEDED(ErrorKind.TOO_MANY_REQUESTS),
    RESERVATION_MISMATCH(ErrorKind.CONFLICT);

    private final ErrorKind kind;

    QuotaError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
