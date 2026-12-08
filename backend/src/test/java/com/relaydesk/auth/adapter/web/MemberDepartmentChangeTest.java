package com.relaydesk.auth.adapter.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.auth.domain.member.MemberRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.ResultActions;

class MemberDepartmentChangeTest extends AdminApiTestBase {
    @Autowired
    JwtDecoder jwtDecoder;

    @Test
    @DisplayName("ADMIN이 부서를 옮기면 그 회원이 다시 로그인한 토큰의 dept 클레임이 바뀐다")
    void moveReachesNextToken() throws Exception {
        long from = newDepartment();
        long to = newDepartment();
        String admin = login(newMember(from, MemberRole.ADMIN));
        long memberId = newMember(from, MemberRole.MEMBER);
        assertThat(jwtDecoder.decode(login(memberId)).<Number>getClaim("dept").longValue()).isEqualTo(from);

        move(admin, memberId, to)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(memberId))
                .andExpect(jsonPath("$.departmentId").value(to));

        assertThat(jwtDecoder.decode(login(memberId)).<Number>getClaim("dept").longValue()).isEqualTo(to);
    }

    @Test
    @DisplayName("없는 부서로 옮기면 404 DEPARTMENT_NOT_FOUND다")
    void unknownDepartment() throws Exception {
        long departmentId = newDepartment();
        String admin = login(newMember(departmentId, MemberRole.ADMIN));

        move(admin, newMember(departmentId, MemberRole.MEMBER), 999_999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_NOT_FOUND"));
    }

    @Test
    @DisplayName("없는 회원은 404 MEMBER_NOT_FOUND이고 부서 id가 없으면 400이다")
    void unknownMemberAndMissingBody() throws Exception {
        long departmentId = newDepartment();
        String admin = login(newMember(departmentId, MemberRole.ADMIN));

        move(admin, 999_999_999L, departmentId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
        mvc.perform(patch("/api/v1/admin/members/{id}/department", 1L).contentType(MediaType.APPLICATION_JSON)
                        .content("{}").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("DEPT_ADMIN은 부서 이동을 부를 수 없다")
    void deptAdminForbidden() throws Exception {
        long departmentId = newDepartment();
        String deptAdmin = login(newMember(departmentId, MemberRole.DEPT_ADMIN));

        move(deptAdmin, newMember(departmentId, MemberRole.MEMBER), newDepartment())
                .andExpect(status().isForbidden());
    }

    private ResultActions move(String token, long memberId, long departmentId) throws Exception {
        return mvc.perform(patch("/api/v1/admin/members/{id}/department", memberId)
                .contentType(MediaType.APPLICATION_JSON).content("{\"departmentId\":" + departmentId + "}")
                .header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }
}
