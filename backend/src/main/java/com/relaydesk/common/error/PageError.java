package com.relaydesk.common.error;

public enum PageError implements ErrorCode {
    INVALID_CURSOR(ErrorKind.INVALID);

    private final ErrorKind kind;

    PageError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
