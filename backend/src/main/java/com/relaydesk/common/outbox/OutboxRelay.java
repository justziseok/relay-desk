package com.relaydesk.common.outbox;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class OutboxRelay {
    private static final int BATCH_SIZE = 100;

    private final OutboxMessageRepository repository;
    private final Map<String, List<OutboxHandler>> handlers;
    private final TransactionTemplate tx;

    public OutboxRelay(OutboxMessageRepository repository, List<OutboxHandler> handlers, TransactionTemplate tx) {
        this.repository = repository;
        // 한 이벤트를 여러 컨텍스트가 받을 수 있습니다(예: CompletionRecorded → audit, usage)
        this.handlers = handlers.stream().collect(Collectors.groupingBy(OutboxHandler::eventType));
        this.tx = tx;
    }

    // TODO: 실패한 메시지가 큐 맨 앞을 막음. attempts 컬럼과 재시도 상한은 유실·중복 검증 때 추가
    @Scheduled(fixedDelayString = "${outbox.relay.delay-ms:1000}")
    public void relay() {
        for (int i = 0; i < BATCH_SIZE; i++) {
            if (!Boolean.TRUE.equals(tx.execute(status -> processNext()))) {
                return;
            }
        }
    }

    /** 한 메시지의 모든 핸들러와 완료 표시가 한 트랜잭션입니다. 하나가 실패하면 전부 롤백되고 다음 실행에서 모두 다시 받습니다. */
    private boolean processNext() {
        Optional<OutboxMessage> next = repository.lockNextUnprocessed();
        if (next.isEmpty()) {
            return false;
        }
        OutboxMessage message = next.get();
        List<OutboxHandler> targets = handlers.getOrDefault(message.getEventType(), List.of());
        if (targets.isEmpty()) {
            throw new IllegalStateException("Outbox 핸들러 없음: " + message.getEventType());
        }
        for (OutboxHandler handler : targets) {
            handler.handle(message.getPayload());
        }
        message.markProcessed();
        return true;
    }
}
