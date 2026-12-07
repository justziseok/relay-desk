package com.relaydesk.common.outbox;

/** 같은 DB 안에서 이벤트를 처리하는 소비자. 처리와 처리 완료 표시가 한 트랜잭션이라 중복 처리되지 않습니다. */
public interface OutboxHandler {
    String eventType();

    void handle(String payload);
}
