package com.relaydesk.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import com.relaydesk.auth.application.dto.ChangeMemberDepartmentCommand;
import com.relaydesk.auth.application.dto.ChangeMemberRoleCommand;
import com.relaydesk.auth.application.dto.ReviewSignUpCommand;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.AdminScope;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.auth.domain.member.MemberRole;
import com.relaydesk.auth.domain.member.MemberStatus;
import com.relaydesk.auth.domain.member.SignUpDecision;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
    ChangeMemberDepartmentUseCase changeDepartment;

    @Autowired
    ChangeMemberRoleUseCase changeRole;

    @Autowired
    MemberRepository members;

    @Autowired
    DepartmentRepository departments;

    @Autowired
    TransactionTemplate tx;

    @Test
    @DisplayName("두 관리자가 같은 가입을 동시에 승인·거절하면 하나만 성공하고 나머지는 MEMBER_NOT_PENDING이다")
    void onlyOneDecisionWins() throws InterruptedException {
        long departmentId = newDepartment();
        long memberId = newPendingMember(departmentId);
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

    @Test
    @DisplayName("부서 이동이 회원을 읽은 뒤 승인이 들어와도 승인과 이동이 모두 남는다")
    void departmentMoveKeepsApproval() throws Exception {
        long departmentId = newDepartment();
        long target = newDepartment();
        long memberId = newPendingMember(departmentId);

        writeWhileApproving(memberId, () -> changeDepartment.execute(new ChangeMemberDepartmentCommand(memberId, target)));

        Member after = tx.execute(s -> members.getById(memberId));
        assertThat(after.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(after.getDepartmentId()).isEqualTo(target);
    }

    @Test
    @DisplayName("역할 변경이 회원을 읽은 뒤 승인이 들어와도 승인과 역할이 모두 남는다")
    void roleChangeKeepsApproval() throws Exception {
        long memberId = newPendingMember(newDepartment());

        writeWhileApproving(memberId,
                () -> changeRole.execute(new ChangeMemberRoleCommand(0L, memberId, MemberRole.DEPT_ADMIN)));

        Member after = tx.execute(s -> members.getById(memberId));
        assertThat(after.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(after.getRole()).isEqualTo(MemberRole.DEPT_ADMIN);
    }

    /**
     * writer를 바깥 트랜잭션 안에서 실행해 회원을 읽게 하고, 승인이 끝나기를 최대 2초 기다린 뒤 커밋합니다.
     * writer가 잠그지 않으면 승인이 먼저 커밋되고 writer의 전체 컬럼 UPDATE가 상태를 PENDING으로 덮습니다.
     * 잠그면 승인이 writer의 커밋까지 기다렸다가 바뀐 행 위에서 승인합니다.
     */
    private void writeWhileApproving(long memberId, Runnable writer) throws Exception {
        AdminScope admin = new AdminScope(0L, MemberRole.ADMIN, 0L);
        CountDownLatch read = new CountDownLatch(1);
        CountDownLatch approved = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> writing = pool.submit(() -> tx.executeWithoutResult(s -> {
                writer.run();
                read.countDown();
                awaitQuietly(approved);
            }));
            Future<?> approving = pool.submit(() -> {
                read.await();
                reviewSignUp.execute(new ReviewSignUpCommand(admin, memberId, SignUpDecision.APPROVE));
                approved.countDown();
                return null;
            });
            writing.get();
            approving.get();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private long newDepartment() {
        return tx.execute(s -> departments.save(Department.create("부서-" + System.nanoTime(), Instant.now())).getId());
    }

    private long newPendingMember(long departmentId) {
        return tx.execute(s -> members.save(Member.signUp(
                "p-" + System.nanoTime() + "@example.com", "hash", "대기자", departmentId, Instant.now())).getId());
    }
}
