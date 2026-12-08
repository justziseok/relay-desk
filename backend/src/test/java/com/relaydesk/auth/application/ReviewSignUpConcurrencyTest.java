package com.relaydesk.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import com.relaydesk.auth.application.dto.ReviewSignUpCommand;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.AdminScope;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.auth.domain.member.MemberRole;
import com.relaydesk.auth.domain.member.SignUpDecision;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create",
        "auth.jwt-secret=test-secret-test-secret-test-secret-0123"})
class ReviewSignUpConcurrencyTest {
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

    static {
        mysql.start();
        redis.start();
    }

    @Autowired
    ReviewSignUpUseCase reviewSignUp;

    @Autowired
    MemberRepository members;

    @Autowired
    DepartmentRepository departments;

    @Autowired
    TransactionTemplate tx;

    @Test
    @DisplayName("두 관리자가 같은 가입을 동시에 승인·거절하면 하나만 성공하고 나머지는 MEMBER_NOT_PENDING이다")
    void onlyOneDecisionWins() throws InterruptedException {
        long departmentId = tx.execute(s -> departments.save(Department.create("동시성", Instant.now())).getId());
        long memberId = tx.execute(s -> members.save(
                Member.signUp("race@example.com", "hash", "대기자", departmentId, Instant.now())).getId());
        AdminScope admin = new AdminScope(0L, MemberRole.ADMIN, departmentId);

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger notPending = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 10; i++) {
                SignUpDecision decision = i % 2 == 0 ? SignUpDecision.APPROVE : SignUpDecision.REJECT;
                pool.submit(() -> {
                    start.await();
                    try {
                        reviewSignUp.execute(new ReviewSignUpCommand(admin, memberId, decision));
                        succeeded.incrementAndGet();
                    } catch (BusinessException e) {
                        if (e.getError() == AuthError.MEMBER_NOT_PENDING) {
                            notPending.incrementAndGet();
                        }
                    }
                    return null;
                });
            }
            start.countDown();
        } // close()가 모든 작업이 끝날 때까지 기다림

        assertThat(succeeded).hasValue(1);
        assertThat(notPending).hasValue(9);
    }
}
