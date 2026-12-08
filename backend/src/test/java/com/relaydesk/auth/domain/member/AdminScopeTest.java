package com.relaydesk.auth.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminScopeTest {
    private static final long MY_DEPT = 1L;
    private static final long OTHER_DEPT = 2L;

    private final AdminScope admin = new AdminScope(10L, MemberRole.ADMIN, MY_DEPT);
    private final AdminScope deptAdmin = new AdminScope(11L, MemberRole.DEPT_ADMIN, MY_DEPT);

    private static Member memberIn(long departmentId) {
        return Member.signUp("kim@example.com", "hash", "김직원", departmentId, Instant.parse("2026-12-08T00:00:00Z"));
    }

    @Test
    @DisplayName("ADMIN은 요청한 부서를 그대로 쓰고, 없으면 전체(null)를 본다")
    void adminChoosesAnyDepartment() {
        assertThat(admin.departmentFilter(null)).isNull();
        assertThat(admin.departmentFilter(OTHER_DEPT)).isEqualTo(OTHER_DEPT);
        assertThat(admin.departmentFilter(MY_DEPT)).isEqualTo(MY_DEPT);
    }

    @Test
    @DisplayName("DEPT_ADMIN은 부서를 생략하면 자기 부서이고, 자기 부서를 골라도 통과한다")
    void deptAdminDefaultsToOwnDepartment() {
        assertThat(deptAdmin.departmentFilter(null)).isEqualTo(MY_DEPT);
        assertThat(deptAdmin.departmentFilter(MY_DEPT)).isEqualTo(MY_DEPT);
    }

    @Test
    @DisplayName("DEPT_ADMIN이 다른 부서를 고르면 DEPARTMENT_ACCESS_DENIED")
    void deptAdminCannotChooseOtherDepartment() {
        assertThatThrownBy(() -> deptAdmin.departmentFilter(OTHER_DEPT))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(AuthError.DEPARTMENT_ACCESS_DENIED);
    }

    @Test
    @DisplayName("DEPT_ADMIN에게 다른 부서 회원은 MEMBER_NOT_FOUND로 숨긴다")
    void otherDepartmentMemberIsHidden() {
        assertThatThrownBy(() -> deptAdmin.ensureCanManage(memberIn(OTHER_DEPT)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(AuthError.MEMBER_NOT_FOUND);
    }

    @Test
    @DisplayName("같은 부서 회원은 DEPT_ADMIN이, 모든 회원은 ADMIN이 다룰 수 있다")
    void canManage() {
        assertThatCode(() -> deptAdmin.ensureCanManage(memberIn(MY_DEPT))).doesNotThrowAnyException();
        assertThatCode(() -> admin.ensureCanManage(memberIn(OTHER_DEPT))).doesNotThrowAnyException();
    }
}
