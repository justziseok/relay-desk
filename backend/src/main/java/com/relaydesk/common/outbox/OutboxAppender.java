package com.relaydesk.common.outbox;

import com.relaydesk.common.domain.DomainEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OutboxAppender {
    private final OutboxMessageRepository repository;
    private final JsonMapper json;

    public OutboxAppender(OutboxMessageRepository repository, JsonMapper json) {
        this.repository = repository;
        this.json = json;
    }

    /** 상태 변경과 같은 트랜잭션에서만 호출합니다. 트랜잭션 밖에서 부르면 예외가 납니다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(DomainEvent event) {
        repository.save(OutboxMessage.of(event.getClass().getSimpleName(), json.writeValueAsString(event)));
    }
}
