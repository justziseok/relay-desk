package com.relaydesk.auth.adapter.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.auth.domain.member.MemberRole;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.json.JsonMapper;

/** 관리 API 통합 테스트의 공통 준비입니다. 회원은 실제 DB에 만들고 토큰은 실제 로그인으로 받습니다. */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create",
        "auth.jwt-secret=test-secret-test-secret-test-secret-0123"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
abstract class AdminApiTestBase {
    static final String PASSWORD = "correct-horse-battery";

    // 하위 테스트 클래스가 Spring 컨텍스트를 공유하므로, 클래스마다 껐다 켜지 않고 JVM 동안 하나만 띄웁니다
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

    static {
        mysql.start();
        redis.start();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    MemberRepository members;

    @Autowired
    DepartmentRepository departments;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JsonMapper json;

    long newDepartment() {
        return tx.execute(s -> departments.save(Department.create("부서-" + System.nanoTime(), Instant.now())).getId());
    }

    /** 승인된 회원을 만들고 id를 돌려줍니다. 로그인용 이메일은 email(id)로 구합니다. */
    long newMember(long departmentId, MemberRole role) {
        return tx.execute(s -> {
            String email = "m-" + System.nanoTime() + "@example.com";
            Member member = Member.signUp(email, passwordEncoder.encode(PASSWORD), "김직원", departmentId, Instant.now());
            member.approve(Instant.now());
            member.changeRole(role, 0L); // 테스트용 시드이므로 id 0인 가상의 관리자가 바꾼 것으로 둡니다
            return members.save(member).getId();
        });
    }

    String email(long memberId) {
        return tx.execute(s -> members.getById(memberId).getEmail());
    }

    /** 승인을 기다리는 회원을 만들고 id를 돌려줍니다. */
    long newPendingMember(long departmentId) {
        return tx.execute(s -> members.save(Member.signUp("p-" + System.nanoTime() + "@example.com",
                passwordEncoder.encode(PASSWORD), "대기자", departmentId, Instant.now())).getId());
    }

    String login(long memberId) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email(memberId), PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("accessToken").asString();
    }

    static String bearer(String token) {
        return "Bearer " + token;
    }
}
