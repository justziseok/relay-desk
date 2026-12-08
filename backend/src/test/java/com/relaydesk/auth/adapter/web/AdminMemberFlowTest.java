package com.relaydesk.auth.adapter.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.auth.domain.member.MemberRole;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

class AdminMemberFlowTest extends AdminApiTestBase {
    @Autowired
    JwtDecoder jwtDecoder;

    @Test
    @DisplayName("ADMIN이 역할을 바꾸면 그 회원이 다시 로그인한 토큰의 role이 바뀐다")
    void roleChangeReachesNextToken() throws Exception {
        long departmentId = newDepartment();
        String admin = login(newMember(departmentId, MemberRole.ADMIN));
        long memberId = newMember(departmentId, MemberRole.MEMBER);
        assertThat(jwtDecoder.decode(login(memberId)).getClaimAsString("role")).isEqualTo("MEMBER");

        call(patch("/api/v1/admin/members/{id}/role", memberId), admin, "{\"role\":\"DEPT_ADMIN\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(memberId))
                .andExpect(jsonPath("$.role").value("DEPT_ADMIN"));

        assertThat(jwtDecoder.decode(login(memberId)).getClaimAsString("role")).isEqualTo("DEPT_ADMIN");
    }

    @Test
    @DisplayName("DEPT_ADMIN의 목록은 자기 부서 회원만, 키셋 두 페이지로 이어진다")
    void deptAdminSeesOwnDepartmentOnly() throws Exception {
        long mine = newDepartment();
        long other = newDepartment();
        long deptAdminId = newMember(mine, MemberRole.DEPT_ADMIN);
        List<Long> expected = new ArrayList<>(List.of(newMember(mine, MemberRole.MEMBER),
                newMember(mine, MemberRole.MEMBER), newMember(mine, MemberRole.MEMBER)));
        expected.add(deptAdminId);
        newMember(other, MemberRole.MEMBER);
        String token = login(deptAdminId);

        JsonNode first = body(call(get("/api/v1/admin/members?size=2"), token, null).andExpect(status().isOk()));
        JsonNode second = body(call(get("/api/v1/admin/members?size=2&cursor=" + first.get("nextCursor").asString()),
                token, null).andExpect(status().isOk()));

        List<Long> ids = new ArrayList<>();
        first.get("items").forEach(item -> ids.add(item.get("id").asLong()));
        second.get("items").forEach(item -> ids.add(item.get("id").asLong()));
        assertThat(ids).containsExactlyInAnyOrderElementsOf(expected).isSortedAccordingTo((a, b) -> Long.compare(b, a));
        assertThat(second.get("nextCursor").isNull()).isTrue();
        second.get("items").forEach(item -> assertThat(item.get("departmentId").asLong()).isEqualTo(mine));
    }

    @Test
    @DisplayName("DEPT_ADMIN은 자기 부서를 지정하면 200, 다른 부서면 403 DEPARTMENT_ACCESS_DENIED")
    void deptAdminDepartmentParameter() throws Exception {
        long mine = newDepartment();
        long other = newDepartment();
        String token = login(newMember(mine, MemberRole.DEPT_ADMIN));

        call(get("/api/v1/admin/members?departmentId=" + mine), token, null).andExpect(status().isOk());
        call(get("/api/v1/admin/members?departmentId=" + other), token, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DEPARTMENT_ACCESS_DENIED"));
    }

    @Test
    @DisplayName("ADMIN은 다른 부서를 고를 수 있고 status로 거를 수 있다")
    void adminFilters() throws Exception {
        long mine = newDepartment();
        long other = newDepartment();
        String token = login(newMember(mine, MemberRole.ADMIN));
        long pending = newPendingMember(other);
        long active = newMember(other, MemberRole.MEMBER);

        call(get("/api/v1/admin/members?departmentId=" + other), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(active))
                .andExpect(jsonPath("$.items[1].id").value(pending))
                .andExpect(jsonPath("$.items[1].approvedAt").isEmpty());
        call(get("/api/v1/admin/members?departmentId=" + other + "&status=PENDING"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"))
                .andExpect(jsonPath("$.nextCursor").isEmpty());
    }

    @Test
    @DisplayName("자기 역할은 409, 없는 회원은 404, role이 없으면 400")
    void roleChangeErrors() throws Exception {
        long adminId = newMember(newDepartment(), MemberRole.ADMIN);
        String token = login(adminId);

        call(patch("/api/v1/admin/members/{id}/role", adminId), token, "{\"role\":\"MEMBER\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CANNOT_CHANGE_OWN_ROLE"));
        call(patch("/api/v1/admin/members/{id}/role", Long.MAX_VALUE), token, "{\"role\":\"MEMBER\"}")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
        call(patch("/api/v1/admin/members/{id}/role", adminId), token, "{}").andExpect(status().isBadRequest());
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String token, String content) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, bearer(token));
        if (content != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(content);
        }
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
