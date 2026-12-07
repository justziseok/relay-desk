package com.relaydesk.usage.domain;

import com.relaydesk.common.error.BusinessException;
import java.time.YearMonth;
import java.util.Optional;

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
