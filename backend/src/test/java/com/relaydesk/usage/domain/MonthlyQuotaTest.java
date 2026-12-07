package com.relaydesk.usage.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.relaydesk.common.error.BusinessException;
import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
