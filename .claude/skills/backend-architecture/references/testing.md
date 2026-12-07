# 테스트

| 계층 | 도구 | 원칙 |
|---|---|---|
| domain | JUnit 5, AssertJ | 목을 쓰지 않습니다. 업무 규칙은 여기서 검증합니다 |
| application | JUnit 5, Mockito | 리포지토리, 포트, 다른 컨텍스트 공개 서비스만 목으로 바꿉니다 |
| adapter.persistence | `@DataJpaTest`, Testcontainers MySQL | H2 대신 실제 MySQL을 씁니다(락, 네이티브 쿼리) |
| adapter.gemini, groq | WireMock | 200, 4xx, 429, 5xx, 타임아웃 응답을 재현합니다 |
| 구조 | ArchUnit | 구조 규칙 5개. 모든 PR에서 실행합니다 |
| 파일 | SourceRulesTest | 파일당 최상위 타입 하나, 200줄 이하 |

테스트 위치는 main과 같은 패키지(`src/test/java/com/relaydesk/<context>/<계층>/`)입니다. 테스트 이름은 `@DisplayName`에 한국어로 적습니다. import는 생략했습니다.

**검증 상태:** 모든 예시는 Java 21 문법 검사를 통과했습니다. `ArchitectureTest`, `SourceRulesTest`, `MonthlyQuotaTest`, `MonthlyQuotaConcurrencyTest`는 `backend/`에서 그대로 실행해 통과했고, 일부러 깨뜨려 실패하는 것도 확인했습니다(#27). 다른 컨텍스트의 domain을 import하면 `ArchitectureTest`의 컨텍스트 규칙이 실패하고, `findForUpdate`의 `@Lock`을 빼면 동시성 테스트에서 10건이 모두 예약에 성공해 실패합니다. 나머지 예시는 그 코드를 만드는 PR에서 실행해 확인합니다.

## 의존성

버전은 Spring Boot 4.1.3 BOM을 따르고, BOM에 없는 WireMock과 ArchUnit만 직접 고정합니다. WireMock 4.x는 아직 베타라 3.x를 씁니다(#28).

```groovy
testImplementation 'org.springframework.boot:spring-boot-starter-test'
testImplementation 'org.springframework.boot:spring-boot-starter-data-jpa-test'
testImplementation 'org.springframework.boot:spring-boot-testcontainers'
testImplementation 'org.testcontainers:testcontainers-junit-jupiter'
testImplementation 'org.testcontainers:testcontainers-mysql'
testImplementation 'org.wiremock:wiremock-standalone:3.13.2'
testImplementation 'com.tngtech.archunit:archunit-junit5:1.5.1'
```

## 아키텍처 테스트

새 컨텍스트를 만들면 `CONTEXTS` 목록에 추가합니다.

`ArchitectureTest.java`

```java
package com.relaydesk;

class ArchitectureTest {
    private static final List<String> CONTEXTS =
            List.of("auth", "chat", "gateway", "guard", "usage", "template", "audit");

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.relaydesk");

    @Test
    @DisplayName("domain은 application, adapter, config, Spring을 모른다")
    void domainIsPure() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..application..", "..adapter..", "..config..", "org.springframework..")
                .check(CLASSES);
    }

    @Test
    @DisplayName("application은 adapter를 모른다")
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAPackage("..adapter..")
                .check(CLASSES);
    }

    @Test
    @DisplayName("다른 컨텍스트의 domain, adapter, config를 import하지 않는다 (application만 호출)")
    void contextsTalkThroughApplication() {
        for (String context : CONTEXTS) {
            String root = "com.relaydesk." + context;
            noClasses().that().resideOutsideOfPackage(root + "..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(root + ".domain..", root + ".adapter..", root + ".config..")
                    .check(CLASSES);
        }
    }

    @Test
    @DisplayName("application(하위 도메인 패키지 포함) 바로 아래에는 UseCase만 둔다")
    void onlyUseCasesAtApplicationRoot() {
        classes().that().resideInAPackage("com.relaydesk.*.application..")
                .and().resideOutsideOfPackages("..dto..", "..service..", "..util..", "..port..")
                .and().areTopLevelClasses()
                .should().haveSimpleNameEndingWith("UseCase")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    @DisplayName("common은 업무 컨텍스트를 모른다")
    void commonDoesNotKnowContexts() {
        String[] contextPackages = CONTEXTS.stream().map(c -> "com.relaydesk." + c + "..").toArray(String[]::new);
        noClasses().that().resideInAPackage("com.relaydesk.common..")
                .should().dependOnClassesThat().resideInAnyPackage(contextPackages)
                .check(CLASSES);
    }
}
```

## 파일 규칙 테스트

줄 수 기준을 바꾸려면 `MAX_LINES`를 고치고 SKILL.md도 함께 고칩니다.

`SourceRulesTest.java`

```java
package com.relaydesk;

class SourceRulesTest {
    private static final int MAX_LINES = 200;

    // 들여쓰기 없이 줄 맨 앞에서 시작하는 선언만 최상위 타입으로 봅니다. 중첩 타입은 들여쓰기가 있습니다
    private static final Pattern TOP_LEVEL_TYPE = Pattern.compile(
            "^(?:(?:public|protected|private|abstract|final|sealed|non-sealed|static|strictfp)\\s+)*"
                    + "(?:class|interface|enum|record|@interface)\\s+(\\w+)",
            Pattern.MULTILINE);

    private static List<Path> sources() throws IOException {
        try (Stream<Path> paths = Files.walk(Path.of("src/main/java"))) {
            return paths.filter(path -> path.toString().endsWith(".java")).toList();
        }
    }

    @Test
    @DisplayName("파일 하나에 최상위 타입 하나, 파일 이름은 타입 이름과 같다")
    void oneTopLevelTypePerFile() throws IOException {
        SoftAssertions softly = new SoftAssertions();
        for (Path file : sources()) {
            List<String> types = TOP_LEVEL_TYPE.matcher(Files.readString(file)).results()
                    .map(match -> match.group(1))
                    .toList();
            String expected = file.getFileName().toString().replace(".java", "");
            softly.assertThat(types).as(file.toString()).hasSizeLessThanOrEqualTo(1);
            if (!types.isEmpty()) {
                softly.assertThat(types.get(0)).as(file.toString()).isEqualTo(expected);
            }
        }
        softly.assertAll();
    }

    @Test
    @DisplayName("파일은 200줄 이하")
    void filesStayShort() throws IOException {
        SoftAssertions softly = new SoftAssertions();
        for (Path file : sources()) {
            softly.assertThat(Files.readAllLines(file)).as(file.toString()).hasSizeLessThanOrEqualTo(MAX_LINES);
        }
        softly.assertAll();
    }
}
```

## 도메인 테스트

`usage/domain/MonthlyQuotaTest.java`

```java
package com.relaydesk.usage.domain;

class MonthlyQuotaTest {
    private final MonthlyQuota quota = MonthlyQuota.open(1L, YearMonth.of(2026, 12), 10_000);

    @Test
    @DisplayName("남은 한도보다 많이 예약할 수 없다")
    void cannotReserveMoreThanRemaining() {
        quota.reserve(8_000);

        assertThatThrownBy(() -> quota.reserve(3_000))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(QuotaError.QUOTA_EXCEEDED));
    }

    @Test
    @DisplayName("정산하면 예약이 실제 사용량으로 바뀐다")
    void settleMovesReservationToUsage() {
        quota.reserve(3_000);

        quota.settle(3_000, 1_200);

        assertThat(quota.getReservedTokens()).isZero();
        assertThat(quota.getUsedTokens()).isEqualTo(1_200);
        assertThat(quota.remaining()).isEqualTo(8_800);
    }

    @Test
    @DisplayName("예약보다 많이 해제할 수 없다")
    void cannotReleaseMoreThanReserved() {
        quota.reserve(1_000);

        assertThatThrownBy(() -> quota.release(2_000))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(QuotaError.RESERVATION_MISMATCH));
    }
}
```

민감정보 규칙은 맞게 잡는 예와 잘못 잡으면 안 되는 예를 함께 둡니다.

`guard/domain/PiiMaskerTest.java`

```java
package com.relaydesk.guard.domain;

class PiiMaskerTest {
    private final PiiMasker masker = new PiiMasker();

    @Test
    @DisplayName("주민번호와 카드번호를 종류 표시로 바꾼다")
    void masksRrnAndCard() {
        MaskedText result = masker.mask("주민번호 900101-1234567, 카드 1234-5678-9012-3456로 결제");

        assertThat(result.text()).isEqualTo("주민번호 [주민번호], 카드 [카드번호]로 결제");
        assertThat(result.detected()).isEqualTo(Map.of(PiiType.RRN, 1, PiiType.CARD, 1));
    }

    @Test
    @DisplayName("전화번호를 계좌번호로 잘못 보지 않는다")
    void phoneIsNotAccount() {
        MaskedText result = masker.mask("연락처 010-1234-5678, 계좌 3333-01-1234567");

        assertThat(result.text()).isEqualTo("연락처 [전화번호], 계좌 [계좌번호]");
    }

    @Test
    @DisplayName("날짜와 평범한 숫자는 건드리지 않는다")
    void leavesDatesAlone() {
        MaskedText result = masker.mask("2026-12-07 회의, 참석 12명");

        assertThat(result.text()).isEqualTo("2026-12-07 회의, 참석 12명");
        assertThat(result.totalCount()).isZero();
    }
}
```

## 유스케이스 테스트

`TransactionTemplate`은 콜백을 바로 실행하도록 목으로 바꿉니다. 외부 호출이 실패했을 때 예약을 돌려놓는지가 가장 중요한 확인입니다.

`chat/application/SendMessageUseCaseTest.java`

```java
package com.relaydesk.chat.application;

class SendMessageUseCaseTest {
    private final MessageRecorder recorder = mock(MessageRecorder.class);
    private final MaskingService masking = mock(MaskingService.class);
    private final QuotaService quota = mock(QuotaService.class);
    private final CompletionService completions = mock(CompletionService.class);
    private final TransactionTemplate tx = mock(TransactionTemplate.class);
    private final SendMessageUseCase useCase = new SendMessageUseCase(recorder, masking, quota, completions, tx);

    private final SendMessageCommand command = new SendMessageCommand(7L, 3L, 11L, 1L, "안녕");
    private final Reservation reservation = new Reservation(7L, YearMonth.of(2026, 12), 2_050);

    @BeforeEach
    void setUp() {
        // TransactionTemplate은 콜백을 바로 실행하도록 바꿉니다
        when(tx.execute(any())).thenAnswer(invocation ->
                invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(mock(TransactionStatus.class)));
        doAnswer(invocation -> {
            invocation.<Consumer<TransactionStatus>>getArgument(0).accept(mock(TransactionStatus.class));
            return null;
        }).when(tx).executeWithoutResult(any());
        when(masking.mask("안녕")).thenReturn(new MaskResult("안녕", 0));
        when(quota.openMonth(7L)).thenReturn(YearMonth.of(2026, 12));
        when(quota.reserve(7L, YearMonth.of(2026, 12), 2)).thenReturn(reservation);
    }

    @Test
    @DisplayName("한도 행 준비는 예약 트랜잭션보다 먼저, 트랜잭션 밖에서 한다")
    void opensMonthBeforeReservationTransaction() {
        when(completions.complete(eq(1L), anyList())).thenReturn(new CompletionOutcome(1L, "반가워요", 5, 7, 10, false));
        when(recorder.recordAnswer(any(), any(), anyInt())).thenReturn(mock(Message.class));

        useCase.execute(command);

        InOrder order = inOrder(quota, tx);
        order.verify(quota).openMonth(7L);
        order.verify(tx).execute(any());
        order.verify(quota).reserve(7L, YearMonth.of(2026, 12), 2);
    }

    @Test
    @DisplayName("응답을 받으면 실제 토큰으로 정산하고 답변을 기록한다")
    void settlesWithActualTokens() {
        CompletionOutcome outcome = new CompletionOutcome(1L, "반가워요", 5, 7, 10, false);
        Message answer = mock(Message.class);
        when(answer.getId()).thenReturn(99L);
        when(completions.complete(eq(1L), anyList())).thenReturn(outcome);
        when(recorder.recordAnswer(command, outcome, 0)).thenReturn(answer);

        SendMessageResult result = useCase.execute(command);

        assertThat(result.messageId()).isEqualTo(99L);
        verify(quota).settle(reservation, 12L);
        verify(quota, never()).release(any());
    }

    @Test
    @DisplayName("모든 모델이 실패하면 예약을 돌려놓고 실패를 기록한다")
    void releasesReservationWhenAllProvidersFail() {
        when(completions.complete(eq(1L), anyList()))
                .thenThrow(new BusinessException(GatewayError.ALL_PROVIDERS_UNAVAILABLE));

        assertThatThrownBy(() -> useCase.execute(command)).isInstanceOf(BusinessException.class);

        verify(quota).release(reservation);
        verify(recorder).recordFailure(command, "ALL_PROVIDERS_UNAVAILABLE");
        verify(quota, never()).settle(any(), anyLong());
    }
}
```

## 동시성 테스트

한도 정합성은 실제 MySQL에서 스레드를 동시에 돌려 확인합니다. `@DataJpaTest`는 테스트마다 트랜잭션을 걸기 때문에 `NOT_SUPPORTED`로 끄고, 스레드마다 따로 커밋합니다. 마이그레이션 도구를 정하기 전까지는 `ddl-auto=create`를 씁니다. `create-drop`은 쓰지 않습니다. `@Container` 컨테이너는 테스트 클래스가 끝나면 멈추는데, 캐시된 Spring 컨텍스트는 JVM이 끝날 때 닫히면서 이미 멈춘 DB에 drop을 보내 커넥션을 30초 기다립니다(#28).

`usage/adapter/persistence/MonthlyQuotaConcurrencyTest.java`

```java
package com.relaydesk.usage.adapter.persistence;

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
```

행 생성(`openMonth`)과 예약(`reserve`)을 함께 거치는 경로는 `QuotaService`를 붙여 따로 확인합니다. 이 경로는 메시지 전송과 똑같이 `openMonth`를 트랜잭션 밖에서 부르고, 그다음 트랜잭션 안에서 `reserve`를 부릅니다. 한도 초과(`QUOTA_EXCEEDED`)가 아닌 예외, 특히 데드락(MySQL 1213)이 하나라도 나면 실패합니다(ADR 0006).

`usage/application/service/QuotaServiceConcurrencyTest.java`

```java
package com.relaydesk.usage.application.service;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED) // openMonth는 트랜잭션 밖에서만 부를 수 있음
@Import({MonthlyQuotaPersistenceAdapter.class, QuotaService.class, QuotaServiceConcurrencyTest.Config.class})
@Testcontainers
class QuotaServiceConcurrencyTest {
    // 글자 수 0이면 예상 토큰은 MAX_OUTPUT_TOKENS(2,048)라서, 기본 한도 10,240이면 정확히 5건이 들어감
    private static final long LIMIT = 5 * TokenEstimatePolicy.MAX_OUTPUT_TOKENS;

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    QuotaService quota;

    @Autowired
    MonthlyQuotaRepository quotas;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    DataSource dataSource;

    @TestConfiguration
    static class Config {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-07T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        }

        @Bean
        UsageProperties usageProperties() {
            return new UsageProperties(LIMIT, new UsageProperties.RateLimit(20, 200));
        }
    }

    @Test
    @DisplayName("그달 행이 없을 때 동시에 10건을 보내면 행은 1개만 생기고 5건만 예약된다")
    void createsOneRowWhenMonthIsMissing() throws InterruptedException {
        Outcome outcome = sendConcurrently(1L, 10);

        assertThat(outcome.unexpected()).isEmpty();
        assertThat(outcome.succeeded()).hasValue(5);
        Integer rows = new JdbcTemplate(dataSource).queryForObject(
                "select count(*) from monthly_quota where member_id = 1 and quota_month = '2026-12'", Integer.class);
        assertThat(rows).isEqualTo(1);
        assertThat(reservedTokens(1L)).isEqualTo(LIMIT);
    }

    @Test
    @DisplayName("그달 행이 있을 때 동시에 10건을 보내면 데드락 없이 정확히 5건만 예약된다")
    void reservesWithoutDeadlockWhenMonthExists() throws InterruptedException {
        quota.openMonth(2L);

        Outcome outcome = sendConcurrently(2L, 10);

        assertThat(outcome.unexpected()).isEmpty(); // 데드락(1213)이 나면 여기에 담김
        assertThat(outcome.succeeded()).hasValue(5);
        assertThat(reservedTokens(2L)).isEqualTo(LIMIT);
    }

    /** 메시지 전송과 같은 순서: 트랜잭션 밖에서 openMonth → 트랜잭션 안에서 reserve. */
    private Outcome sendConcurrently(long memberId, int requests) throws InterruptedException {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Outcome outcome = new Outcome(new AtomicInteger(), new ConcurrentLinkedQueue<>());
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(requests)) {
            for (int i = 0; i < requests; i++) {
                pool.submit(() -> {
                    start.await();
                    try {
                        YearMonth month = quota.openMonth(memberId);
                        tx.executeWithoutResult(status -> quota.reserve(memberId, month, 0));
                        outcome.succeeded().incrementAndGet();
                    } catch (BusinessException e) {
                        if (e.getError() != QuotaError.QUOTA_EXCEEDED) {
                            outcome.unexpected().add(e);
                        }
                    } catch (RuntimeException e) {
                        outcome.unexpected().add(e);
                    }
                    return null;
                });
            }
            start.countDown();
        }
        return outcome;
    }

    private long reservedTokens(long memberId) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return tx.execute(status -> quotas.getForUpdate(memberId, YearMonth.of(2026, 12)).getReservedTokens());
    }

    private record Outcome(AtomicInteger succeeded, Queue<Exception> unexpected) {
    }
}
```

## 외부 API 어댑터 테스트

WireMock으로 제공사 응답을 재현해서, 어떤 응답이 대체 모델 전환으로 이어지는지 확인합니다.

`gateway/adapter/gemini/GeminiLlmClientTest.java`

```java
package com.relaydesk.gateway.adapter.gemini;

@WireMockTest
class GeminiLlmClientTest {
    private static final CompletionRequest REQUEST =
            new CompletionRequest("gemini-test", List.of(new ChatTurn("user", "안녕")));

    private GeminiLlmClient client(WireMockRuntimeInfo wireMock) {
        return new GeminiLlmClient(RestClient.builder(), "test-key", wireMock.getHttpBaseUrl());
    }

    @Test
    @DisplayName("성공 응답을 본문과 토큰 수로 번역한다")
    void translatesSuccess(WireMockRuntimeInfo wireMock) {
        stubFor(post(urlPathMatching("/models/.*")).willReturn(okJson("""
                {"candidates":[{"content":{"parts":[{"text":"반가워요"}]}}],
                 "usageMetadata":{"promptTokenCount":5,"candidatesTokenCount":7}}
                """)));

        assertThat(client(wireMock).complete(REQUEST)).isEqualTo(new CompletionResult.Completed("반가워요", 5, 7));
    }

    @Test
    @DisplayName("429는 사용 불가로 바꿔 대체 모델로 넘어갈 수 있게 한다")
    void rateLimitIsUnavailable(WireMockRuntimeInfo wireMock) {
        stubFor(post(urlPathMatching("/models/.*")).willReturn(aResponse().withStatus(429)));

        assertThat(client(wireMock).complete(REQUEST)).isInstanceOf(CompletionResult.Unavailable.class);
    }

    @Test
    @DisplayName("400은 거절로 바꿔 대체 모델로 넘어가지 않게 한다")
    void badRequestIsRejected(WireMockRuntimeInfo wireMock) {
        stubFor(post(urlPathMatching("/models/.*")).willReturn(aResponse().withStatus(400)));

        assertThat(client(wireMock).complete(REQUEST)).isInstanceOf(CompletionResult.Rejected.class);
    }
}
```

## 인증이 필요한 통합 테스트

`@SpringBootTest` + `@AutoConfigureMockMvc`로 띄우고, MySQL과 함께 Redis 컨테이너를 붙입니다. 시크릿은 테스트 속성으로 넣고, 실제 LLM 대신 `llm.fake.enabled=true`를 켭니다. 인증 흐름 전체(가입 → 로그인 → 재발급 → 로그아웃)는 auth 컨텍스트의 `adapter/web` 테스트에서 한 번 검증합니다. 재발급 테스트는 로그인 응답의 `Set-Cookie`에서 리프레시 토큰 쿠키를 꺼내 다시 보내고, 쿠키에 `HttpOnly`와 `SameSite=Strict`가 붙었는지도 확인합니다.

```java
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create",
        "auth.jwt-secret=test-secret-test-secret-test-secret-0123",
        "llm.fake.enabled=true",
        "llm.fake.delay-ms=0"})
@AutoConfigureMockMvc
@Testcontainers
class XxxFlowTest {
    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

    // ...
}
```

로그인이 필요한 API는 `/api/v1/auth/login`으로 받은 액세스 토큰을 `Authorization: Bearer <accessToken>` 헤더에 넣어 부릅니다.
