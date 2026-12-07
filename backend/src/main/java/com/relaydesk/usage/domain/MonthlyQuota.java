package com.relaydesk.usage.domain;

import com.relaydesk.common.error.BusinessException;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.YearMonth;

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
