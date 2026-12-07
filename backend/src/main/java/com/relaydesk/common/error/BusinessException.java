package com.relaydesk.common.error;

public class BusinessException extends RuntimeException {
    private final ErrorCode error;

    public BusinessException(ErrorCode error) {
        this(error, error.name());
    }

    public BusinessException(ErrorCode error, String message) {
        super(message);
        this.error = error;
    }

    public ErrorCode getError() {
        return error;
    }
}
