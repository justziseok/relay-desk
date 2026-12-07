package com.relaydesk.usage.adapter.persistence;

import com.relaydesk.usage.domain.MonthlyQuota;
import com.relaydesk.usage.domain.MonthlyQuotaRepository;
import java.time.YearMonth;
import java.util.Optional;
import org.springframework.stereotype.Repository;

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
