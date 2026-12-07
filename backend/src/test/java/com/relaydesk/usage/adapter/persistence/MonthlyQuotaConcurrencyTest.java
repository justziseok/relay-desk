package com.relaydesk.usage.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import com.relaydesk.common.error.BusinessException;
import com.relaydesk.usage.domain.MonthlyQuota;
import com.relaydesk.usage.domain.MonthlyQuotaRepository;
import java.time.YearMonth;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED) // 테스트 트랜잭션을 끄고 스레드마다 따로 커밋
@Import(MonthlyQuotaPersistenceAdapter.class)
@Testcontainers
class MonthlyQuotaConcurrencyTest {
    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    MonthlyQuotaRepository quotas;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("한도 10,000에 2,000씩 동시에 10건을 예약하면 정확히 5건만 성공한다")
    void concurrentReservationsNeverExceedLimit() throws InterruptedException {
        YearMonth month = YearMonth.of(2026, 12);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> quotas.save(MonthlyQuota.open(1L, month, 10_000)));

        AtomicInteger succeeded = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 10; i++) {
                pool.submit(() -> {
                    start.await();
                    try {
                        tx.executeWithoutResult(status -> quotas.getForUpdate(1L, month).reserve(2_000));
                        succeeded.incrementAndGet();
                    } catch (BusinessException expected) {
                        // 한도 초과는 예상한 실패
                    }
                    return null;
                });
            }
            start.countDown();
        } // close()가 모든 작업이 끝날 때까지 기다림

        assertThat(succeeded).hasValue(5);
        MonthlyQuota after = tx.execute(status -> quotas.getForUpdate(1L, month));
        assertThat(after.getReservedTokens()).isEqualTo(10_000);
    }
}
