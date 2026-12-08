package com.relaydesk.auth.domain.member;

import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;

/** 관리자가 볼 수 있는 부서 범위입니다. ADMIN은 전체, 그 밖의 관리자는 자기 부서만 봅니다. */
public record AdminScope(long memberId, MemberRole role, long departmentId) {
    /** 목록 조회에 쓸 부서 조건입니다. null이면 부서를 가리지 않습니다. */
    public Long departmentFilter(Long requested) {
        if (role == MemberRole.ADMIN) {
            return requested;
        }
        if (requested == null || requested == departmentId) {
            return departmentId;
        }
        throw new BusinessException(AuthError.DEPARTMENT_ACCESS_DENIED);
    }

    /** 다른 부서 회원은 존재 자체를 숨기려고 MEMBER_NOT_FOUND로 답합니다. */
    public void ensureCanManage(Member member) {
        if (role != MemberRole.ADMIN && member.getDepartmentId() != departmentId) {
            throw new BusinessException(AuthError.MEMBER_NOT_FOUND);
        }
    }
}
