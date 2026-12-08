package com.relaydesk.auth.adapter.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create",
        "auth.jwt-secret=test-secret-test-secret-test-secret-0123",
        "logging.level.com.relaydesk=DEBUG",
        "logging.level.org.springframework.security=DEBUG"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE) // 실패 때 요청 덤프가 로그 검사에 섞이지 않게 함
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class AuthFlowTest {
    private static final String PASSWORD = "correct-horse-battery";

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

    @Autowired
    MockMvc mvc;

    @Autowired
    MemberRepository members;

    @Autowired
    DepartmentRepository departments;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JwtDecoder jwtDecoder;

    @Autowired
    JsonMapper json;

    long departmentId;

    @BeforeEach
    void setUp() {
        departmentId = tx.execute(status ->
                departments.save(Department.create("부서-" + System.nanoTime(), Instant.now())).getId());
    }

    @Test
    @DisplayName("가입 → 승인 → 로그인 → 재발급 → 같은 토큰 재사용 거절 → 로그아웃")
    void fullFlow(CapturedOutput output) throws Exception {
        String email = "Flow-" + System.nanoTime() + "@Example.com";
        long memberId = signUp(email).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString().transform(this::memberId);
        Member saved = members.findById(memberId).orElseThrow();
        assertThat(saved.getEmail()).isEqualTo(email.toLowerCase());
        assertThat(saved.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");

        decide(memberId, member -> member.approve(Instant.now()));
        MvcResult login = login(email, PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(1800))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();
        String setCookie = login.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=1209600");
        String accessToken = json.readTree(login.getResponse().getContentAsString()).get("accessToken").asString();
        Jwt jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(String.valueOf(memberId));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("MEMBER");
        assertThat(((Number) jwt.getClaim("dept")).longValue()).isEqualTo(departmentId);
        assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(1800));

        mvc.perform(get("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(memberId))
                .andExpect(jsonPath("$.department.id").value(departmentId));

        String firstRefresh = cookieValue(setCookie);
        MvcResult refreshed = refresh(firstRefresh).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty()).andReturn();
        String secondRefresh = cookieValue(refreshed.getResponse().getHeader(HttpHeaders.SET_COOKIE));
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);

        refresh(firstRefresh).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"))
                .andExpect(result -> assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                        .contains("Max-Age=0"));

        mvc.perform(post("/api/v1/auth/logout").cookie(new Cookie("refreshToken", secondRefresh)))
                .andExpect(status().isNoContent())
                .andExpect(result -> assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                        .contains("refreshToken=;", "Max-Age=0"));
        refresh(secondRefresh).andExpect(status().isUnauthorized());

        assertThat(output.getAll()).doesNotContain(PASSWORD, firstRefresh, secondRefresh, accessToken);
    }

    @Test
    @DisplayName("같은 이메일로 다시 가입하면 409 EMAIL_TAKEN (대소문자 무시)")
    void duplicateEmail() throws Exception {
        String email = "dup-" + System.nanoTime() + "@example.com";
        signUp(email).andExpect(status().isCreated());

        signUp(email.toUpperCase()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    @DisplayName("비밀번호가 틀리거나 없는 이메일이면 401 INVALID_CREDENTIALS")
    void invalidCredentials() throws Exception {
        String email = approvedMember();

        login(email, "wrong-password-123").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        login("nobody-" + System.nanoTime() + "@example.com", PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("PENDING 회원 로그인은 403 MEMBER_NOT_APPROVED")
    void pendingLogin() throws Exception {
        String email = "pending-" + System.nanoTime() + "@example.com";
        signUp(email).andExpect(status().isCreated());

        login(email, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_APPROVED"));
    }

    @Test
    @DisplayName("REJECTED 회원 로그인은 403 MEMBER_REJECTED")
    void rejectedLogin() throws Exception {
        String email = "rejected-" + System.nanoTime() + "@example.com";
        long memberId = signUp(email).andReturn().getResponse().getContentAsString().transform(this::memberId);
        decide(memberId, member -> member.reject(Instant.now()));

        login(email, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MEMBER_REJECTED"));
    }

    @Test
    @DisplayName("쿠키 없이 또는 모르는 토큰으로 재발급하면 401 REFRESH_TOKEN_INVALID")
    void refreshWithoutValidToken() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));
        refresh("not-a-real-token").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("토큰 없이 또는 잘못된 토큰으로 보호 경로를 부르면 401")
    void protectedPathNeedsToken() throws Exception {
        mvc.perform(get("/api/v1/members/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("요청 검증에 실패하면 400 INVALID이고 응답에 입력값을 싣지 않는다")
    void invalidSignUp() throws Exception {
        mvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\",\"name\":\"\",\"departmentId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("short"));
    }

    @Test
    @DisplayName("없는 부서로 가입하면 404 DEPARTMENT_NOT_FOUND")
    void unknownDepartment() throws Exception {
        mvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signUpBody("dept-" + System.nanoTime() + "@example.com", Long.MAX_VALUE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_NOT_FOUND"));
    }

    private String approvedMember() throws Exception {
        String email = "member-" + System.nanoTime() + "@example.com";
        long memberId = signUp(email).andReturn().getResponse().getContentAsString().transform(this::memberId);
        decide(memberId, member -> member.approve(Instant.now()));
        return email;
    }

    private void decide(long memberId, Consumer<Member> decision) {
        tx.executeWithoutResult(status -> decision.accept(members.findById(memberId).orElseThrow()));
    }

    private ResultActions signUp(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signUpBody(email, departmentId)));
    }

    private String signUpBody(String email, long department) {
        return """
                {"email":"%s","password":"%s","name":"김직원","departmentId":%d}""".formatted(email, PASSWORD, department);
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refreshToken", token)));
    }

    private long memberId(String body) {
        return json.readTree(body).get("memberId").asLong();
    }

    private static String cookieValue(String setCookie) {
        return setCookie.substring("refreshToken=".length(), setCookie.indexOf(';'));
    }
}
