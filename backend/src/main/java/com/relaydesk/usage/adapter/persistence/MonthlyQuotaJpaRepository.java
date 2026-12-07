package com.relaydesk.usage.adapter.persistence;

import com.relaydesk.usage.domain.MonthlyQuota;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
