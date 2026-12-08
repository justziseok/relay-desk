# 코드 템플릿

Java 21, Spring Boot 4.1 기준 예시입니다. 파일 하나에 최상위 타입 하나씩 두었고, import는 생략했습니다. 새 코드는 이름만 바꿔 이 모양을 따릅니다.

**검증 상태:** 모든 예시는 Java 21 문법 검사를 통과했습니다. common(error, web, outbox)과 usage 예시는 `backend/`에 그대로 옮겨 Spring Boot 4.1.3과 함께 컴파일했습니다(#27). 옮길 때 import만 더했습니다. guard, gateway, chat, audit 예시는 아직 Spring과 함께 컴파일하지 않았습니다. 그 컨텍스트를 처음 만드는 PR에서 옮겨 컴파일한 뒤 이 문단을 고칩니다.

## 공통: 에러

컨텍스트마다 `XxxError` enum을 만들고, HTTP 상태는 `GlobalExceptionHandler`에서만 정합니다.

`common/error/ErrorKind.java`

```java
package com.relaydesk.common.error;

public enum ErrorKind { INVALID, UNAUTHORIZED, FORBIDDEN, NOT_FOUND, CONFLICT, TOO_MANY_REQUESTS, EXTERNAL }
```

`common/error/ErrorCode.java`

```java
package com.relaydesk.common.error;

/** 컨텍스트별 XxxError enum이 구현합니다. name()은 enum이 제공합니다. */
public interface ErrorCode {
    String name();

    ErrorKind kind();
}
```

`common/error/BusinessException.java`

```java
package com.relaydesk.common.error;

public class BusinessException extends RuntimeException {
    private final ErrorCode error;

    public BusinessException(ErrorCode error) {
        this(error, error.name());
    }

    public BusinessException(ErrorCode error, String message) {
        super(message);
        this.error = error;
    }

    public ErrorCode getError() {
        return error;
    }
}
```

`common/web/dto/ErrorResponse.java`

```java
package com.relaydesk.common.web.dto;

public record ErrorResponse(String code, String message) {
}
```

`common/web/GlobalExceptionHandler.java`

```java
package com.relaydesk.common.web;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> business(BusinessException e) {
        return ResponseEntity.status(toStatus(e.getError().kind()))
                .body(new ErrorResponse(e.getError().name(), e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(ErrorKind.INVALID.name(), e.getMessage()));
    }

    private static HttpStatus toStatus(ErrorKind kind) {
        return switch (kind) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED; // INVALID_CREDENTIALS, REFRESH_TOKEN_INVALID
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case TOO_MANY_REQUESTS -> HttpStatus.TOO_MANY_REQUESTS;
            case EXTERNAL -> HttpStatus.BAD_GATEWAY;
        };
    }
}
```

## 애그리거트와 Repository

필드는 `private`, 생성은 정적 팩토리, 규칙은 메서드에 둡니다. JPA용 기본 생성자는 `protected`로 숨깁니다. Repository 인터페이스와 `getBy` default 메서드는 domain의 한 파일에 둡니다.

`usage/domain/MonthlyQuota.java`

```java
package com.relaydesk.usage.domain;

/** 회원 한 명의 한 달 토큰 한도. 예약 → 정산(또는 해제) 순서로만 바뀝니다. */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "quota_month"}))
public class MonthlyQuota {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long memberId;

    private String quotaMonth; // "2026-12". YEAR_MONTH는 MySQL 예약어라 쓰지 않음

    private long limitTokens;

    private long usedTokens;

    private long reservedTokens;

    private Instant createdAt;

    private Instant updatedAt;

    protected MonthlyQuota() {
    }

    private MonthlyQuota(long memberId, YearMonth month, long limitTokens) {
        if (limitTokens < 0) {
            throw new IllegalArgumentException("한도는 0 이상이어야 합니다: " + limitTokens);
        }
        this.memberId = memberId;
        this.quotaMonth = month.toString();
        this.limitTokens = limitTokens;
    }

    public static MonthlyQuota open(long memberId, YearMonth month, long limitTokens) {
        return new MonthlyQuota(memberId, month, limitTokens);
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public long remaining() {
        return limitTokens - usedTokens - reservedTokens;
    }

    public void reserve(long tokens) {
        requirePositive(tokens);
        if (tokens > remaining()) {
            throw new BusinessException(QuotaError.QUOTA_EXCEEDED);
        }
        reservedTokens += tokens;
    }

    /** 예약을 실제 사용량으로 바꿉니다. 응답은 이미 받았으므로 실제가 예약보다 많아도 기록합니다. */
    public void settle(long reserved, long actual) {
        requireReserved(reserved);
        if (actual < 0) {
            throw new IllegalArgumentException("사용량은 0 이상이어야 합니다: " + actual);
        }
        reservedTokens -= reserved;
        usedTokens += actual;
    }

    /** 모델 호출이 실패하면 예약을 돌려놓습니다. */
    public void release(long reserved) {
        requireReserved(reserved);
        reservedTokens -= reserved;
    }

    private void requireReserved(long reserved) {
        requirePositive(reserved);
        if (reserved > reservedTokens) {
            throw new BusinessException(QuotaError.RESERVATION_MISMATCH);
        }
    }

    private static void requirePositive(long tokens) {
        if (tokens <= 0) {
            throw new IllegalArgumentException("토큰 수는 양수여야 합니다: " + tokens);
        }
    }

    public Long getId() {
        return id;
    }

    public long getMemberId() {
        return memberId;
    }

    public YearMonth getQuotaMonth() {
        return YearMonth.parse(quotaMonth);
    }

    public long getUsedTokens() {
        return usedTokens;
    }

    public long getReservedTokens() {
        return reservedTokens;
    }
}
```

`usage/domain/QuotaError.java`

```java
package com.relaydesk.usage.domain;

public enum QuotaError implements ErrorCode {
    QUOTA_NOT_FOUND(ErrorKind.NOT_FOUND),
    QUOTA_EXCEEDED(ErrorKind.TOO_MANY_REQUESTS),
    RESERVATION_MISMATCH(ErrorKind.CONFLICT);

    private final ErrorKind kind;

    QuotaError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
```

`usage/domain/TokenEstimatePolicy.java`

```java
package com.relaydesk.usage.domain;

/** 모델 호출 전에 예약할 토큰 수. 한국어는 글자당 토큰이 많아서 넉넉하게 잡고, 정산 때 실제 값으로 맞춥니다. */
public final class TokenEstimatePolicy {
    public static final long MAX_OUTPUT_TOKENS = 2_048;

    private TokenEstimatePolicy() {
    }

    public static long forPrompt(int promptChars) {
        if (promptChars < 0) {
            throw new IllegalArgumentException("글자 수는 0 이상이어야 합니다: " + promptChars);
        }
        return promptChars + MAX_OUTPUT_TOKENS;
    }
}
```

`usage/domain/MonthlyQuotaRepository.java`

```java
package com.relaydesk.usage.domain;

public interface MonthlyQuotaRepository {
    MonthlyQuota save(MonthlyQuota quota);

    /** 잠그지 않고 그달 행이 있는지만 봅니다. */
    boolean exists(long memberId, YearMonth month);

    /** 그달 행이 없을 때만 넣습니다. 이미 있으면 아무것도 바꾸지 않습니다. 동시에 불려도 유니크 키 때문에 한 행만 남습니다. 예약 트랜잭션 안에서 부르지 않습니다(ADR 0006). */
    void insertIfAbsent(long memberId, YearMonth month, long limitTokens);

    /** 행 잠금(SELECT ... FOR UPDATE)을 잡고 읽습니다. 트랜잭션 안에서만 부릅니다. */
    Optional<MonthlyQuota> findForUpdate(long memberId, YearMonth month);

    default MonthlyQuota getForUpdate(long memberId, YearMonth month) {
        return findForUpdate(memberId, month).orElseThrow(() -> new BusinessException(QuotaError.QUOTA_NOT_FOUND));
    }
}
```

## Persistence 어댑터

Spring Data는 이 패키지 밖으로 나가지 않습니다. 한도처럼 동시 요청이 몰리는 행은 비관적 락으로 읽고, 비교와 변경은 도메인 메서드가 합니다. 락을 빼면 [testing.md](testing.md)의 동시성 테스트가 실패해야 합니다.

`usage/adapter/persistence/MonthlyQuotaJpaRepository.java`

```java
package com.relaydesk.usage.adapter.persistence;

public interface MonthlyQuotaJpaRepository extends JpaRepository<MonthlyQuota, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from MonthlyQuota q where q.memberId = :memberId and q.quotaMonth = :month")
    Optional<MonthlyQuota> findForUpdate(@Param("memberId") long memberId, @Param("month") String month);

    boolean existsByMemberIdAndQuotaMonth(long memberId, String quotaMonth);

    // insert ignore는 유니크 위반 말고 다른 오류(값 잘림 등)도 경고로 삼키므로 쓰지 않음.
    // 시각은 UTC로 저장하므로 now(6)가 아니라 utc_timestamp(6)를 씀(now는 세션 시간대를 따름)
    @Modifying
    @Query(value = """
            insert into monthly_quota
                (member_id, quota_month, limit_tokens, used_tokens, reserved_tokens, created_at, updated_at)
            values (:memberId, :month, :limit, 0, 0, utc_timestamp(6), utc_timestamp(6))
            on duplicate key update id = id
            """, nativeQuery = true)
    void insertIfAbsent(@Param("memberId") long memberId, @Param("month") String month, @Param("limit") long limit);
}
```

`usage/adapter/persistence/MonthlyQuotaPersistenceAdapter.java`

```java
package com.relaydesk.usage.adapter.persistence;

@Repository
public class MonthlyQuotaPersistenceAdapter implements MonthlyQuotaRepository {
    private final MonthlyQuotaJpaRepository jpa;

    public MonthlyQuotaPersistenceAdapter(MonthlyQuotaJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public MonthlyQuota save(MonthlyQuota quota) {
        return jpa.save(quota);
    }

    @Override
    public boolean exists(long memberId, YearMonth month) {
        return jpa.existsByMemberIdAndQuotaMonth(memberId, month.toString());
    }

    @Override
    public void insertIfAbsent(long memberId, YearMonth month, long limitTokens) {
        jpa.insertIfAbsent(memberId, month.toString(), limitTokens);
    }

    @Override
    public Optional<MonthlyQuota> findForUpdate(long memberId, YearMonth month) {
        return jpa.findForUpdate(memberId, month.toString());
    }
}
```

## 다른 컨텍스트가 부르는 공개 서비스

값만 돌려주고, 같은 트랜잭션에서만 불려야 하는 메서드에는 `MANDATORY`를 붙입니다.

`usage/application/dto/Reservation.java`

```java
package com.relaydesk.usage.application.dto;

/** 예약한 달을 함께 들고 다녀서, 월이 바뀌는 순간에 응답이 와도 예약한 달로 정산합니다. */
public record Reservation(long memberId, YearMonth month, long tokens) {
}
```

`usage/application/service/QuotaService.java`

```java
package com.relaydesk.usage.application.service;

/** chat이 부르는 usage의 공개 API. 모든 메서드는 호출하는 쪽 트랜잭션 안에서만 부릅니다. */
@Service
public class QuotaService {
    private final MonthlyQuotaRepository quotas;
    private final UsageProperties properties;
    private final Clock clock; // usage/config에서 Asia/Seoul로 등록합니다. 월 경계가 KST입니다
    private final TransactionTemplate requiresNew;

    public QuotaService(
            MonthlyQuotaRepository quotas, UsageProperties properties, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.quotas = quotas;
        this.properties = properties;
        this.clock = clock;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 예약 트랜잭션보다 먼저, 트랜잭션 밖에서 부릅니다. 그달 행이 없으면 기본 한도로 만들어 커밋하고 그 달을 돌려줍니다.
     * 행 생성을 예약과 같은 트랜잭션에 두면 중복 키 공유 잠금과 FOR UPDATE가 엇갈려 데드락이 납니다(ADR 0006).
     */
    @Transactional(propagation = Propagation.NEVER)
    public YearMonth openMonth(long memberId) {
        YearMonth month = YearMonth.now(clock);
        if (!quotas.exists(memberId, month)) {
            requiresNew.executeWithoutResult(
                    status -> quotas.insertIfAbsent(memberId, month, properties.defaultMonthlyLimitTokens()));
        }
        return month;
    }

    /** openMonth가 돌려준 달을 받습니다. 월이 바뀌는 순간에도 만든 행과 잠글 행이 같은 달입니다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Reservation reserve(long memberId, YearMonth month, int promptChars) {
        long tokens = TokenEstimatePolicy.forPrompt(promptChars);
        // 행 잠금 하나로 같은 회원의 동시 요청을 줄 세운 뒤, 한도 비교는 도메인 메서드가 합니다
        quotas.getForUpdate(memberId, month).reserve(tokens);
        return new Reservation(memberId, month, tokens);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(Reservation reservation, long actualTokens) {
        quotas.getForUpdate(reservation.memberId(), reservation.month()).settle(reservation.tokens(), actualTokens);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void release(Reservation reservation) {
        quotas.getForUpdate(reservation.memberId(), reservation.month()).release(reservation.tokens());
    }
}
```

`usage/config/UsageProperties.java`

```java
package com.relaydesk.usage.config;

/** usage.default-monthly-limit-tokens=200000, usage.rate-limit.member-per-minute=20, usage.rate-limit.department-per-minute=200 */
@ConfigurationProperties("usage")
public record UsageProperties(long defaultMonthlyLimitTokens, RateLimit rateLimit) {
    public UsageProperties {
        if (defaultMonthlyLimitTokens < 0) {
            throw new IllegalArgumentException("기본 한도는 0 이상이어야 합니다: " + defaultMonthlyLimitTokens);
        }
    }

    public record RateLimit(int memberPerMinute, int departmentPerMinute) {
    }
}
```

`usage/config/UsageConfig.java`

```java
package com.relaydesk.usage.config;

@Configuration
@EnableConfigurationProperties(UsageProperties.class)
public class UsageConfig {
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
```

## 도메인 서비스: 민감정보 마스킹

Spring 없이 계산만 하는 규칙은 domain 서비스로 두고, 정책(어떤 종류를 막을지)만 application에서 설정으로 읽습니다.

`guard/domain/PiiType.java`

```java
package com.relaydesk.guard.domain;

/** 탐지 순서가 곧 선언 순서입니다. 카드번호와 전화번호를 계좌번호보다 먼저 찾아야 잘못 겹치지 않습니다. */
public enum PiiType {
    RRN("주민번호", "\\b\\d{6}-?[1-4]\\d{6}\\b"),
    CARD("카드번호", "\\b\\d{4}-?\\d{4}-?\\d{4}-?\\d{4}\\b"),
    PHONE("전화번호", "\\b01[016789]-?\\d{3,4}-?\\d{4}\\b"),
    ACCOUNT("계좌번호", "\\b\\d{3,6}-\\d{2,6}-\\d{3,8}\\b"), // 마지막 묶음을 3자리 이상으로 해서 날짜(2026-12-07)를 거름
    EMAIL("이메일", "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private final String label;
    private final Pattern pattern;

    PiiType(String label, String regex) {
        this.label = label;
        this.pattern = Pattern.compile(regex);
    }

    public String label() {
        return label;
    }

    public Pattern pattern() {
        return pattern;
    }
}
```

`guard/domain/MaskedText.java`

```java
package com.relaydesk.guard.domain;

public record MaskedText(String text, Map<PiiType, Integer> detected) {
    public MaskedText {
        detected = Map.copyOf(detected);
    }

    public int totalCount() {
        return detected.values().stream().mapToInt(Integer::intValue).sum();
    }
}
```

`guard/domain/PiiMasker.java`

```java
package com.relaydesk.guard.domain;

/** 민감정보를 찾아 종류 표시로 바꿉니다. Spring 없는 순수 계산이라 도메인 서비스로 두고 목 없이 테스트합니다. */
public class PiiMasker {
    public MaskedText mask(String text) {
        String masked = text;
        Map<PiiType, Integer> detected = new EnumMap<>(PiiType.class);
        for (PiiType type : PiiType.values()) {
            Matcher matcher = type.pattern().matcher(masked);
            StringBuilder replaced = new StringBuilder();
            int count = 0;
            while (matcher.find()) {
                count++;
                matcher.appendReplacement(replaced, Matcher.quoteReplacement("[" + type.label() + "]"));
            }
            matcher.appendTail(replaced);
            if (count > 0) {
                detected.put(type, count);
                masked = replaced.toString();
            }
        }
        return new MaskedText(masked, detected);
    }
}
```

`guard/domain/GuardError.java`

```java
package com.relaydesk.guard.domain;

public enum GuardError implements ErrorCode {
    BLOCKED_BY_POLICY(ErrorKind.INVALID);

    private final ErrorKind kind;

    GuardError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
```

`guard/config/GuardProperties.java`

```java
package com.relaydesk.guard.config;

/** guard.blocked-types에 적은 종류가 보이면 마스킹하지 않고 요청을 막습니다. */
@ConfigurationProperties("guard")
public record GuardProperties(Set<PiiType> blockedTypes) {
    public GuardProperties {
        blockedTypes = blockedTypes == null ? Set.of() : Set.copyOf(blockedTypes);
    }
}
```

`guard/application/dto/MaskResult.java`

```java
package com.relaydesk.guard.application.dto;

public record MaskResult(String text, int detectedCount) {
}
```

`guard/application/service/MaskingService.java`

```java
package com.relaydesk.guard.application.service;

/** chat이 부르는 guard의 공개 API. 외부 LLM으로 나가는 본문은 모두 여기를 거칩니다. */
@Service
public class MaskingService {
    private final PiiMasker masker = new PiiMasker();
    private final GuardProperties properties;

    public MaskingService(GuardProperties properties) {
        this.properties = properties;
    }

    public MaskResult mask(String text) {
        MaskedText result = masker.mask(text);
        boolean blocked = result.detected().keySet().stream().anyMatch(properties.blockedTypes()::contains);
        if (blocked) {
            throw new BusinessException(GuardError.BLOCKED_BY_POLICY); // 원문은 예외 메시지에도 넣지 않음
        }
        return new MaskResult(result.text(), result.totalCount());
    }
}
```

## 바깥 시스템 포트와 대체 모델 전환

제공사 응답은 `CompletionResult` 세 가지로 번역합니다. 대체 모델로 넘어가는 판단은 gateway의 공개 서비스가 하고, 트랜잭션 밖에서 불립니다.

`gateway/domain/Provider.java`

```java
package com.relaydesk.gateway.domain;

public enum Provider { GEMINI, GROQ, FAKE }
```

`gateway/domain/GatewayError.java`

```java
package com.relaydesk.gateway.domain;

public enum GatewayError implements ErrorCode {
    MODEL_NOT_FOUND(ErrorKind.NOT_FOUND),
    PROVIDER_REJECTED(ErrorKind.EXTERNAL),
    ALL_PROVIDERS_UNAVAILABLE(ErrorKind.EXTERNAL);

    private final ErrorKind kind;

    GatewayError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
```

`gateway/domain/LlmModel.java`

```java
package com.relaydesk.gateway.domain;

/** 관리자가 등록한 모델 하나. 단가는 100만 토큰당 마이크로달러(1달러 = 1,000,000)입니다. */
@Entity
public class LlmModel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private Provider provider;

    private String providerModel; // 제공사에 보내는 이름. 예: gemini-2.5-flash

    private Long fallbackModelId; // 사용 불가일 때 넘어갈 모델. 없으면 null

    private boolean enabled;

    private long inputPricePerMillion;

    private long outputPricePerMillion;

    protected LlmModel() {
    }

    private LlmModel(Provider provider, String providerModel, long inputPricePerMillion, long outputPricePerMillion) {
        this.provider = provider;
        this.providerModel = providerModel;
        this.inputPricePerMillion = inputPricePerMillion;
        this.outputPricePerMillion = outputPricePerMillion;
        this.enabled = true;
    }

    public static LlmModel register(Provider provider, String providerModel, long inputPrice, long outputPrice) {
        return new LlmModel(provider, providerModel, inputPrice, outputPrice);
    }

    public void fallbackTo(long modelId) {
        if (id != null && id == modelId) {
            throw new IllegalArgumentException("자기 자신을 대체 모델로 둘 수 없습니다");
        }
        this.fallbackModelId = modelId;
    }

    public void disable() {
        this.enabled = false;
    }

    /** 무료 등급이어도 공식 단가로 환산해 대시보드에 보여줍니다. */
    public long costMicros(long inputTokens, long outputTokens) {
        return (inputTokens * inputPricePerMillion + outputTokens * outputPricePerMillion) / 1_000_000;
    }

    public Long getId() {
        return id;
    }

    public Provider getProvider() {
        return provider;
    }

    public String getProviderModel() {
        return providerModel;
    }

    public Long getFallbackModelId() {
        return fallbackModelId;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
```

`gateway/domain/LlmModelRepository.java`

```java
package com.relaydesk.gateway.domain;

public interface LlmModelRepository {
    LlmModel save(LlmModel model);

    Optional<LlmModel> findById(long id);

    default LlmModel getById(long id) {
        return findById(id).orElseThrow(() -> new BusinessException(GatewayError.MODEL_NOT_FOUND));
    }
}
```

`gateway/application/port/ChatTurn.java`

```java
package com.relaydesk.gateway.application.port;

/** role은 user 또는 assistant입니다. 제공사별 이름(Gemini의 model 등)은 어댑터가 바꿉니다. */
public record ChatTurn(String role, String content) {
}
```

`gateway/application/port/CompletionRequest.java`

```java
package com.relaydesk.gateway.application.port;

public record CompletionRequest(String providerModel, List<ChatTurn> turns) {
    public CompletionRequest {
        turns = List.copyOf(turns);
    }
}
```

`gateway/application/port/CompletionResult.java`

```java
package com.relaydesk.gateway.application.port;

/** 제공사 응답을 세 가지로 번역합니다. 사용 불가만 대체 모델로 넘어갑니다. */
public sealed interface CompletionResult {
    record Completed(String text, long inputTokens, long outputTokens) implements CompletionResult {
    }

    /** 400, 401, 403: 요청 자체가 잘못됐으므로 다른 모델로 보내도 소용없습니다. */
    record Rejected(String code, String message) implements CompletionResult {
    }

    /** 429, 5xx, 타임아웃: 지금 응답할 수 없으므로 대체 모델로 넘어갑니다. */
    record Unavailable(String reason) implements CompletionResult {
    }
}
```

`gateway/application/port/LlmClient.java`

```java
package com.relaydesk.gateway.application.port;

/** LLM 제공사 포트. 제공사 응답 형식은 어댑터 밖으로 나오지 않습니다. */
public interface LlmClient {
    Provider provider();

    CompletionResult complete(CompletionRequest request);
}
```

`gateway/application/dto/CompletionOutcome.java`

```java
package com.relaydesk.gateway.application.dto;

public record CompletionOutcome(
        long modelId, String text, long inputTokens, long outputTokens, long costMicros, boolean fallbackUsed) {
    public long totalTokens() {
        return inputTokens + outputTokens;
    }
}
```

`gateway/application/service/CompletionService.java`

```java
package com.relaydesk.gateway.application.service;

/** chat이 부르는 gateway의 공개 API. 트랜잭션 밖에서 부릅니다. 기본 모델이 사용 불가면 대체 모델로 넘어갑니다. */
@Service
public class CompletionService {
    private static final int MAX_ATTEMPTS = 3; // 대체 사슬이 잘못 설정돼 돌고 돌아도 멈추게 함

    private final LlmModelRepository models;
    private final Map<Provider, LlmClient> clients;

    public CompletionService(LlmModelRepository models, List<LlmClient> clients) {
        this.models = models;
        this.clients = clients.stream().collect(Collectors.toMap(LlmClient::provider, Function.identity()));
    }

    public CompletionOutcome complete(long modelId, List<ChatTurn> turns) {
        Long next = modelId;
        for (int attempt = 0; attempt < MAX_ATTEMPTS && next != null; attempt++) {
            LlmModel model = models.getById(next);
            next = model.getFallbackModelId();
            if (!model.isEnabled() || !clients.containsKey(model.getProvider())) {
                continue;
            }
            CompletionResult result = clients.get(model.getProvider())
                    .complete(new CompletionRequest(model.getProviderModel(), turns));
            switch (result) {
                case CompletionResult.Completed done -> {
                    long cost = model.costMicros(done.inputTokens(), done.outputTokens());
                    return new CompletionOutcome(
                            model.getId(), done.text(), done.inputTokens(), done.outputTokens(), cost, attempt > 0);
                }
                case CompletionResult.Rejected rejected ->
                        throw new BusinessException(GatewayError.PROVIDER_REJECTED, rejected.code());
                case CompletionResult.Unavailable unavailable -> {
                    // 다음 모델로 넘어감. 전환 횟수는 지표로 남겨 대시보드(F-25)에서 봅니다
                }
            }
        }
        throw new BusinessException(GatewayError.ALL_PROVIDERS_UNAVAILABLE);
    }
}
```

## 외부 API 어댑터(ACL)

제공사 요청·응답 형식은 package-private `record`로 두고 포트 결과 타입으로 번역합니다. Spring Boot가 만든 `RestClient.Builder`를 받아야 Boot의 JSON 설정이 적용됩니다. Groq 어댑터도 같은 모양으로 만듭니다.

`gateway/adapter/gemini/GeminiRequest.java`

```java
package com.relaydesk.gateway.adapter.gemini;

/** Gemini generateContent 요청 형식. 어댑터 밖으로 나가지 않도록 package-private입니다. */
record GeminiRequest(List<Content> contents) {
    record Content(String role, List<Part> parts) {
    }

    record Part(String text) {
    }

    static GeminiRequest from(List<ChatTurn> turns) {
        return new GeminiRequest(turns.stream()
                .map(turn -> new Content(
                        "assistant".equals(turn.role()) ? "model" : "user", List.of(new Part(turn.content()))))
                .toList());
    }
}
```

`gateway/adapter/gemini/GeminiResponse.java`

```java
package com.relaydesk.gateway.adapter.gemini;

@JsonIgnoreProperties(ignoreUnknown = true)
record GeminiResponse(List<Candidate> candidates, UsageMetadata usageMetadata) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Candidate(Content content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Content(List<Part> parts) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Part(String text) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UsageMetadata(long promptTokenCount, long candidatesTokenCount) {
    }

    CompletionResult toResult() {
        if (candidates == null || candidates.isEmpty() || candidates.get(0).content() == null) {
            return new CompletionResult.Rejected("GEMINI_NO_CANDIDATE", "응답 후보가 없습니다(안전 필터 등)");
        }
        String text = candidates.get(0).content().parts().stream()
                .map(Part::text)
                .collect(Collectors.joining());
        return new CompletionResult.Completed(
                text, usageMetadata.promptTokenCount(), usageMetadata.candidatesTokenCount());
    }
}
```

`gateway/adapter/gemini/GeminiLlmClient.java`

```java
package com.relaydesk.gateway.adapter.gemini;

@Component
public class GeminiLlmClient implements LlmClient {
    private final RestClient client;

    public GeminiLlmClient(
            RestClient.Builder builder,
            @Value("${llm.gemini.api-key}") String apiKey,
            @Value("${llm.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.client = builder
                .baseUrl(baseUrl)
                .defaultHeader("x-goog-api-key", apiKey) // 키를 URL에 넣지 않음. URL은 로그에 남기 쉬움
                .requestFactory(factory)
                .build();
    }

    @Override
    public Provider provider() {
        return Provider.GEMINI;
    }

    @Override
    public CompletionResult complete(CompletionRequest request) {
        try {
            GeminiResponse response = client.post()
                    .uri("/models/{model}:generateContent", request.providerModel())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(GeminiRequest.from(request.turns()))
                    .retrieve()
                    .body(GeminiResponse.class);
            return response.toResult();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 429) {
                return new CompletionResult.Unavailable("GEMINI_RATE_LIMITED"); // 무료 등급 한도 초과
            }
            return new CompletionResult.Rejected("GEMINI_" + e.getStatusCode().value(), e.getStatusText());
        } catch (RestClientException e) { // 5xx, 타임아웃, 연결 실패
            return new CompletionResult.Unavailable("GEMINI_UNAVAILABLE");
        }
    }
}
```

테스트와 부하 테스트에서는 실제 제공사 대신 가짜 모델을 켭니다(`llm.fake.enabled=true`).

`gateway/adapter/fake/FakeLlmClient.java`

```java
package com.relaydesk.gateway.adapter.fake;

/** 테스트·부하 테스트용 가짜 모델. 무료 한도를 쓰지 않고 지연과 장애를 설정으로 흉내 냅니다. */
@Component
@ConditionalOnProperty(name = "llm.fake.enabled", havingValue = "true")
public class FakeLlmClient implements LlmClient {
    private final long delayMs;
    private final double failureRate;

    public FakeLlmClient(
            @Value("${llm.fake.delay-ms:500}") long delayMs,
            @Value("${llm.fake.failure-rate:0}") double failureRate) {
        this.delayMs = delayMs;
        this.failureRate = failureRate;
    }

    @Override
    public Provider provider() {
        return Provider.FAKE;
    }

    @Override
    public CompletionResult complete(CompletionRequest request) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CompletionResult.Unavailable("FAKE_INTERRUPTED");
        }
        if (ThreadLocalRandom.current().nextDouble() < failureRate) {
            return new CompletionResult.Unavailable("FAKE_FAILURE");
        }
        long inputTokens = request.turns().stream().map(ChatTurn::content).mapToLong(String::length).sum();
        return new CompletionResult.Completed("가짜 응답입니다.", inputTokens, 16);
    }
}
```

## 외부 호출을 끼고 여러 컨텍스트를 조율하는 유스케이스

메시지 전송이 이 프로젝트의 중심 흐름입니다([contexts.md](contexts.md)의 "메시지 전송 흐름"). 트랜잭션을 나눕니다: 짧은 트랜잭션(마스킹, 질문 저장, 한도 예약) → 트랜잭션 밖에서 모델 호출 → 결과 반영(정산, 답변 저장, 이벤트). 생성자 의존성이 6개를 넘지 않도록 저장과 이벤트 기록은 `MessageRecorder`로 뽑았습니다.

`chat/domain/ChatError.java`

```java
package com.relaydesk.chat.domain;

public enum ChatError implements ErrorCode {
    CONVERSATION_NOT_FOUND(ErrorKind.NOT_FOUND);

    private final ErrorKind kind;

    ChatError(ErrorKind kind) {
        this.kind = kind;
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }
}
```

`chat/domain/Conversation.java`

```java
package com.relaydesk.chat.domain;

@Entity
public class Conversation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long memberId;

    private String title;

    private Instant createdAt;

    protected Conversation() {
    }

    private Conversation(long memberId, String title) {
        this.memberId = memberId;
        this.title = title;
        this.createdAt = Instant.now();
    }

    public static Conversation start(long memberId, String title) {
        return new Conversation(memberId, title);
    }

    /** 남의 대화는 "없음"으로 답해서 대화가 있는지조차 알려주지 않습니다. */
    public void verifyOwner(long requesterId) {
        if (memberId != requesterId) {
            throw new BusinessException(ChatError.CONVERSATION_NOT_FOUND);
        }
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }
}
```

`chat/domain/ConversationRepository.java`

```java
package com.relaydesk.chat.domain;

public interface ConversationRepository {
    Conversation save(Conversation conversation);

    Optional<Conversation> findById(long id);

    default Conversation getById(long id) {
        return findById(id).orElseThrow(() -> new BusinessException(ChatError.CONVERSATION_NOT_FOUND));
    }
}
```

`chat/domain/MessageRole.java`

```java
package com.relaydesk.chat.domain;

public enum MessageRole { USER, ASSISTANT }
```

`chat/domain/Message.java`

```java
package com.relaydesk.chat.domain;

/** 대화와 따로 존재하는 애그리거트라 conversationId로만 참조합니다. 사용자 발화는 마스킹된 본문만 저장합니다. */
@Entity
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long conversationId;

    @Enumerated(EnumType.STRING)
    private MessageRole role;

    @Column(columnDefinition = "text")
    private String content;

    private Long modelId;

    private long inputTokens;

    private long outputTokens;

    private Instant createdAt;

    protected Message() {
    }

    private Message(long conversationId, MessageRole role, String content, Long modelId, long in, long out) {
        this.conversationId = conversationId;
        this.role = role;
        this.content = content;
        this.modelId = modelId;
        this.inputTokens = in;
        this.outputTokens = out;
        this.createdAt = Instant.now();
    }

    public static Message user(long conversationId, String maskedContent) {
        return new Message(conversationId, MessageRole.USER, maskedContent, null, 0, 0);
    }

    public static Message assistant(long conversationId, long modelId, String text, long in, long out) {
        return new Message(conversationId, MessageRole.ASSISTANT, text, modelId, in, out);
    }

    public Long getId() {
        return id;
    }

    public MessageRole getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }
}
```

`chat/domain/MessageRepository.java`

```java
package com.relaydesk.chat.domain;

public interface MessageRepository {
    Message save(Message message);
}
```

`chat/domain/CompletionRecorded.java`

```java
package com.relaydesk.chat.domain;

/** audit(감사 로그)와 usage(일별 집계)가 받습니다. 원문은 넣지 않습니다. */
public record CompletionRecorded(
        long memberId,
        long departmentId,
        long conversationId,
        long modelId,
        long inputTokens,
        long outputTokens,
        long costMicros,
        int piiCount,
        boolean fallbackUsed,
        Instant occurredAt) implements DomainEvent {
}
```

`chat/domain/CompletionFailed.java`

```java
package com.relaydesk.chat.domain;

public record CompletionFailed(
        long memberId, long departmentId, long conversationId, long modelId, String reason, Instant occurredAt)
        implements DomainEvent {
}
```

`chat/application/dto/SendMessageCommand.java`

```java
package com.relaydesk.chat.application.dto;

public record SendMessageCommand(
        long memberId, long departmentId, long conversationId, long modelId, String content) {
}
```

`chat/application/dto/SendMessageResult.java`

```java
package com.relaydesk.chat.application.dto;

public record SendMessageResult(long messageId, String text, long modelId, boolean fallbackUsed, int maskedCount) {
}
```

`chat/application/util/MessageRecorder.java`

```java
package com.relaydesk.chat.application.util;

/** 메시지 저장과 이벤트 기록을 맡는 도우미. 전송·재생성 유스케이스가 함께 쓰고, 호출하는 쪽 트랜잭션 안에서만 씁니다. */
@Component
public class MessageRecorder {
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final OutboxAppender outbox;
    private final Clock clock;

    public MessageRecorder(
            ConversationRepository conversations, MessageRepository messages, OutboxAppender outbox, Clock clock) {
        this.conversations = conversations;
        this.messages = messages;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Message recordQuestion(SendMessageCommand command, String maskedContent) {
        conversations.getById(command.conversationId()).verifyOwner(command.memberId());
        return messages.save(Message.user(command.conversationId(), maskedContent));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Message recordAnswer(SendMessageCommand command, CompletionOutcome outcome, int piiCount) {
        Message answer = messages.save(Message.assistant(
                command.conversationId(), outcome.modelId(), outcome.text(),
                outcome.inputTokens(), outcome.outputTokens()));
        outbox.append(new CompletionRecorded(
                command.memberId(), command.departmentId(), command.conversationId(), outcome.modelId(),
                outcome.inputTokens(), outcome.outputTokens(), outcome.costMicros(),
                piiCount, outcome.fallbackUsed(), Instant.now(clock)));
        return answer;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFailure(SendMessageCommand command, String reason) {
        outbox.append(new CompletionFailed(
                command.memberId(), command.departmentId(), command.conversationId(), command.modelId(),
                reason, Instant.now(clock)));
    }
}
```

`chat/application/SendMessageUseCase.java`

```java
package com.relaydesk.chat.application;

@Service
public class SendMessageUseCase {
    private final MessageRecorder recorder;
    private final MaskingService masking;
    private final QuotaService quota;
    private final CompletionService completions;
    private final TransactionTemplate tx;

    public SendMessageUseCase(
            MessageRecorder recorder,
            MaskingService masking,
            QuotaService quota,
            CompletionService completions,
            TransactionTemplate tx) {
        this.recorder = recorder;
        this.masking = masking;
        this.quota = quota;
        this.completions = completions;
        this.tx = tx;
    }

    public SendMessageResult execute(SendMessageCommand command) {
        // 0. 트랜잭션 밖: 그달 한도 행이 없으면 만들어 따로 커밋(ADR 0006)
        YearMonth month = quota.openMonth(command.memberId());

        // 1. 짧은 트랜잭션: 마스킹(차단이면 여기서 끝) → 질문 저장 → 한도 예약을 함께 커밋
        Prepared prepared = tx.execute(status -> {
            MaskResult masked = masking.mask(command.content());
            recorder.recordQuestion(command, masked.text());
            Reservation reservation = quota.reserve(command.memberId(), month, masked.text().length());
            return new Prepared(masked, reservation);
        });

        // 2. 트랜잭션 밖에서 모델 호출. 응답을 기다리는 동안 DB 커넥션과 한도 행 잠금을 잡지 않음
        CompletionOutcome outcome = callModel(command, prepared);

        // 3. 결과 반영: 실제 토큰으로 정산, 답변 저장, 이벤트 기록을 한 트랜잭션으로
        Message answer = tx.execute(status -> {
            quota.settle(prepared.reservation(), outcome.totalTokens());
            return recorder.recordAnswer(command, outcome, prepared.masked().detectedCount());
        });
        return new SendMessageResult(
                answer.getId(), outcome.text(), outcome.modelId(), outcome.fallbackUsed(),
                prepared.masked().detectedCount());
    }

    private CompletionOutcome callModel(SendMessageCommand command, Prepared prepared) {
        try {
            // 대화 맥락(F-06)은 MessageHistoryReader 포트를 만들어 이 목록에 붙입니다
            return completions.complete(command.modelId(), List.of(new ChatTurn("user", prepared.masked().text())));
        } catch (BusinessException e) {
            // 모든 모델이 실패하거나 거절됨: 예약을 돌려놓고 실패를 기록한 뒤 그대로 던짐
            tx.executeWithoutResult(status -> {
                quota.release(prepared.reservation());
                recorder.recordFailure(command, e.getError().name());
            });
            throw e;
        }
    }

    private record Prepared(MaskResult masked, Reservation reservation) {
    }
}
```

## 컨트롤러

회원 id와 부서는 JWT에서 꺼냅니다. 요청 본문으로 받지 않습니다.

`chat/adapter/web/dto/SendMessageRequest.java`

```java
package com.relaydesk.chat.adapter.web.dto;

public record SendMessageRequest(@Positive long modelId, @NotBlank @Size(max = 8_000) String content) {
    public SendMessageCommand toCommand(long memberId, long departmentId, long conversationId) {
        return new SendMessageCommand(memberId, departmentId, conversationId, modelId, content);
    }
}
```

`chat/adapter/web/dto/SendMessageResponse.java`

```java
package com.relaydesk.chat.adapter.web.dto;

public record SendMessageResponse(long messageId, String text, long modelId, boolean fallbackUsed, int maskedCount) {
    public static SendMessageResponse from(SendMessageResult result) {
        return new SendMessageResponse(
                result.messageId(), result.text(), result.modelId(), result.fallbackUsed(), result.maskedCount());
    }
}
```

`chat/adapter/web/ChatController.java`

```java
package com.relaydesk.chat.adapter.web;

@RestController
@RequestMapping("/api/v1/conversations")
public class ChatController {
    private final SendMessageUseCase sendMessage;

    public ChatController(SendMessageUseCase sendMessage) {
        this.sendMessage = sendMessage;
    }

    // 회원과 부서는 JWT에서 꺼냄. auth 컨텍스트 코드를 import하지 않음
    @PostMapping("/{conversationId}/messages")
    public SendMessageResponse send(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long conversationId,
            @Valid @RequestBody SendMessageRequest request) {
        long memberId = Long.parseLong(jwt.getSubject());
        Number departmentId = jwt.getClaim("dept");
        return SendMessageResponse.from(
                sendMessage.execute(request.toCommand(memberId, departmentId.longValue(), conversationId)));
    }
}
```

## Outbox

`append`는 트랜잭션 안에서만 부를 수 있습니다. 소비자는 `OutboxHandler`를 구현하고, 다른 컨텍스트 클래스 대신 자기 타입으로 읽습니다. JSON은 Spring Boot 4가 등록하는 Jackson 3 `JsonMapper`를 씁니다.

`common/domain/DomainEvent.java`

```java
package com.relaydesk.common.domain;

/** Outbox로 내보내는 이벤트. 클래스 이름이 eventType이 되므로 이름을 바꾸면 소비자도 바꿔야 합니다. */
public interface DomainEvent {
}
```

`common/outbox/OutboxMessage.java`

```java
package com.relaydesk.common.outbox;

@Entity
public class OutboxMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String eventType;

    @Column(columnDefinition = "json")
    private String payload;

    private Instant createdAt;

    private Instant processedAt;

    protected OutboxMessage() {
    }

    private OutboxMessage(String eventType, String payload) {
        this.eventType = eventType;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public static OutboxMessage of(String eventType, String payload) {
        return new OutboxMessage(eventType, payload);
    }

    public void markProcessed() {
        this.processedAt = Instant.now();
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }
}
```

`common/outbox/OutboxMessageRepository.java`

```java
package com.relaydesk.common.outbox;

public interface OutboxMessageRepository extends JpaRepository<OutboxMessage, Long> {
    @Query(
            value = "select * from outbox_message where processed_at is null order by id limit 1 for update skip locked",
            nativeQuery = true)
    Optional<OutboxMessage> lockNextUnprocessed();
}
```

`common/outbox/OutboxAppender.java`

```java
package com.relaydesk.common.outbox;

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
```

`common/outbox/OutboxHandler.java`

```java
package com.relaydesk.common.outbox;

/** 같은 DB 안에서 이벤트를 처리하는 소비자. 처리와 처리 완료 표시가 한 트랜잭션이라 중복 처리되지 않습니다. */
public interface OutboxHandler {
    String eventType();

    void handle(String payload);
}
```

`common/outbox/OutboxRelay.java`

```java
package com.relaydesk.common.outbox;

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
```

`audit/adapter/event/CompletionRecordedMessage.java`

```java
package com.relaydesk.audit.adapter.event;

/** chat의 이벤트 클래스를 import하지 않고, 필요한 필드만 자기 타입으로 읽습니다. */
@JsonIgnoreProperties(ignoreUnknown = true)
record CompletionRecordedMessage(
        long memberId, long departmentId, long modelId, int piiCount, boolean fallbackUsed, Instant occurredAt) {
}
```

`audit/adapter/event/CompletionRecordedAuditHandler.java`

```java
package com.relaydesk.audit.adapter.event;

@Component
public class CompletionRecordedAuditHandler implements OutboxHandler {
    private final RecordAuditUseCase recordAudit;
    private final JsonMapper json;

    public CompletionRecordedAuditHandler(RecordAuditUseCase recordAudit, JsonMapper json) {
        this.recordAudit = recordAudit;
        this.json = json;
    }

    @Override
    public String eventType() {
        return "CompletionRecorded";
    }

    @Override
    public void handle(String payload) {
        CompletionRecordedMessage message = json.readValue(payload, CompletionRecordedMessage.class);
        recordAudit.execute(new RecordAuditCommand(
                message.memberId(), message.departmentId(), message.modelId(),
                message.piiCount(), message.fallbackUsed(), message.occurredAt()));
    }
}
```

`RecordAuditUseCase`와 `RecordAuditCommand`는 감사 로그(F-22)를 만들 때 작성합니다.

## 인증과 설정(config)

인증 기능을 만들 때 아래 위치와 역할을 따릅니다. 코드가 생기면 그 파일을 기준으로 삼습니다.

| 파일 | 내용 |
|---|---|
| `auth/config/SecurityConfig.java` | 필터 체인(`/api/v1/auth/**`만 공개, `/api/v1/admin/**`은 `ADMIN`·`DEPT_ADMIN`), JWT 인코더·디코더, `PasswordEncoder`, `role` 클레임 → `ROLE_` 권한. 세션은 `STATELESS` |
| `auth/config/AuthProperties.java` | `@ConfigurationProperties("auth")` record. 시크릿 길이를 compact constructor에서 검사합니다 |
| `auth/application/util/TokenIssuer.java` | 여러 유스케이스(로그인, 재발급)가 함께 쓰는 도우미라 `util/`에 둡니다. `subject`, `role`, `dept` 클레임을 넣습니다 |
| `auth/application/service/MemberQueryService.java` | 조회 서비스라 `service/`에 둡니다 |
| `auth/adapter/redis/RedisRefreshTokenStore.java` | `application/port/RefreshTokenStore` 구현. GETDEL로 읽으면서 지웁니다. 키는 토큰의 SHA-256 해시입니다 |
| `auth/adapter/web/util/RefreshTokenCookie.java` | 리프레시 토큰 쿠키를 만들고 지우는 도우미. Controller도 dto도 아니라 `util/`에 둡니다. `ResponseCookie`로 `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth`, 14일을 겁니다 |

로그인과 재발급 응답 본문에는 액세스 토큰만 넣고, 리프레시 토큰은 `Set-Cookie`로만 보냅니다. 재발급 API는 `@CookieValue`로 읽습니다. 로그아웃은 저장소에서 지우고 `Max-Age=0` 쿠키를 보냅니다. 다른 컨텍스트 컨트롤러는 auth를 import하지 않고 위 `ChatController`처럼 `jwt.getSubject()`를 씁니다.
