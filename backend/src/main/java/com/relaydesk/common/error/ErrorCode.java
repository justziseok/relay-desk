package com.relaydesk.common.error;

/** 컨텍스트별 XxxError enum이 구현합니다. name()은 enum이 제공합니다. */
public interface ErrorCode {
    String name();

    ErrorKind kind();
}
