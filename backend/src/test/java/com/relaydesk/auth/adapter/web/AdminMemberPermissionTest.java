package com.relaydesk.auth.adapter.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.auth.domain.member.MemberRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class AdminMemberPermissionTest extends AdminApiTestBase {
    @ParameterizedTest(name = "{0}: 내 정보 {1}, 회원 목록 {2}, 역할 변경 {3}")
    @CsvSource({
            "MEMBER,      200, 403, 403",
            "DEPT_ADMIN,  200, 200, 403",
            "ADMIN,       200, 200, 200"})
    @DisplayName("역할 계층에 따라 엔드포인트별 응답 상태가 정해진다")
    void permissionTable(MemberRole role, int me, int list, int changeRole) throws Exception {
        long departmentId = newDepartment();
        String token = login(newMember(departmentId, role));
        long target = newMember(departmentId, MemberRole.MEMBER);

        call(get("/api/v1/members/me"), token).andExpect(status().is(me));
        call(get("/api/v1/admin/members"), token).andExpect(status().is(list));
        call(patch("/api/v1/admin/members/{id}/role", target).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"MEMBER\"}"), token).andExpect(status().is(changeRole));
    }

    @Test
    @DisplayName("토큰이 없으면 관리 API도 401이다")
    void anonymous() throws Exception {
        mvc.perform(get("/api/v1/admin/members")).andExpect(status().isUnauthorized());
    }

    private ResultActions call(MockHttpServletRequestBuilder request,
            String token) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }
}
