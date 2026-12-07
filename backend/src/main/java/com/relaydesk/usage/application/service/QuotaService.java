package com.relaydesk.usage.application.service;

import com.relaydesk.usage.application.dto.Reservation;
import com.relaydesk.usage.config.UsageProperties;
import com.relaydesk.usage.domain.MonthlyQuotaRepository;
import com.relaydesk.usage.domain.TokenEstimatePolicy;
import java.time.Clock;
import java.time.YearMonth;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
