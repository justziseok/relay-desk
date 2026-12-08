package com.relaydesk.chat.domain;

import com.relaydesk.common.error.ErrorCode;
import com.relaydesk.common.error.ErrorKind;

public enum ChatError implements ErrorCode {
    CONVERSATION_NOT_FOUND(ErrorKind.NOT_FOUND);

    private final ErrorKind kind;

    ChatError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
