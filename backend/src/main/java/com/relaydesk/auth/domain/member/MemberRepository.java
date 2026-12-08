package com.relaydesk.auth.domain.member;

import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import java.util.Optional;

public interface MemberRepository {
    Member save(Member member);

    Optional<Member> findById(long id);

    /** email은 Member.normalizeEmail을 거친 값이어야 합니다. */
    Optional<Member> findByEmail(String email);

    boolean existsByEmail(String email);

    /** 행을 SELECT ... FOR UPDATE로 잠급니다. 트랜잭션 안에서만 부릅니다. */
    Optional<Member> findByIdForUpdate(long id);

    default Member getById(long id) {
        return findById(id).orElseThrow(() -> new BusinessException(AuthError.MEMBER_NOT_FOUND));
    }

    default Member getByIdForUpdate(long id) {
        return findByIdForUpdate(id).orElseThrow(() -> new BusinessException(AuthError.MEMBER_NOT_FOUND));
    }
}
