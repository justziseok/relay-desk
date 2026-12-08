package com.relaydesk.auth.adapter.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.auth.domain.member.MemberRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

class DepartmentApiTest extends AdminApiTestBase {
    @Test
    @DisplayName("토큰 없이 부서 목록을 id 오름차순으로 받고 id와 name만 있다")
    void publicList() throws Exception {
        long first = newDepartment();
        long second = newDepartment();

        JsonNode items = body(mvc.perform(get("/api/v1/auth/departments")).andExpect(status().isOk()))
                .get("items");

        long previous = 0;
        boolean sawFirst = false;
        boolean sawSecond = false;
        for (JsonNode item : items) {
            assertThat(item.propertyNames()).containsExactlyInAnyOrder("id", "name");
            assertThat(item.get("id").asLong()).isGreaterThan(previous);
            previous = item.get("id").asLong();
            sawFirst |= previous == first;
            sawSecond |= previous == second;
        }
        assertThat(sawFirst && sawSecond).isTrue();
    }

    @Test
    @DisplayName("ADMIN이 부서를 만들면 201과 memberCount 0이고, 이름 앞뒤 공백은 지워진다")
    void create() throws Exception {
        String admin = login(newMember(newDepartment(), MemberRole.ADMIN));
        String name = "새 부서 " + System.nanoTime();

        create(admin, "  " + name + " ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.memberCount").value(0))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    @DisplayName("같은 이름으로 만들면 409 DEPARTMENT_NAME_TAKEN이다")
    void duplicateName() throws Exception {
        String admin = login(newMember(newDepartment(), MemberRole.ADMIN));
        String name = "중복 " + System.nanoTime();
        create(admin, name).andExpect(status().isCreated());

        create(admin, name).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEPARTMENT_NAME_TAKEN"));
        create(admin, " " + name).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("빈 이름과 51자 이름은 400이다")
    void invalidName() throws Exception {
        String admin = login(newMember(newDepartment(), MemberRole.ADMIN));

        create(admin, "").andExpect(status().isBadRequest());
        create(admin, "   ").andExpect(status().isBadRequest());
        create(admin, "a".repeat(51)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/admin/departments").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("관리 목록의 memberCount는 ACTIVE 회원만 세고, 회원이 없는 부서는 0이다")
    void memberCount() throws Exception {
        long departmentId = newDepartment();
        long empty = newDepartment();
        String admin = login(newMember(departmentId, MemberRole.ADMIN));
        newMember(departmentId, MemberRole.MEMBER);
        newMember(departmentId, MemberRole.DEPT_ADMIN);
        long rejected = newPendingMember(departmentId);
        newPendingMember(departmentId);
        mvc.perform(post("/api/v1/admin/members/{id}/reject", rejected)
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))).andExpect(status().isOk());

        JsonNode items = body(mvc.perform(get("/api/v1/admin/departments")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))).andExpect(status().isOk())).get("items");

        assertThat(count(items, departmentId)).isEqualTo(3); // ADMIN, MEMBER, DEPT_ADMIN
        assertThat(count(items, empty)).isZero();
    }

    @Test
    @DisplayName("DEPT_ADMIN은 부서 목록과 부서 생성을 부를 수 없고, 이동도 못 한다")
    void deptAdminForbidden() throws Exception {
        long departmentId = newDepartment();
        String token = login(newMember(departmentId, MemberRole.DEPT_ADMIN));
        long target = newMember(departmentId, MemberRole.MEMBER);

        mvc.perform(get("/api/v1/admin/departments").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden());
        create(token, "금지 " + System.nanoTime()).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/admin/members/{id}/department", target).contentType(MediaType.APPLICATION_JSON)
                .content("{\"departmentId\":" + departmentId + "}")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isForbidden());
    }

    private static long count(JsonNode items, long departmentId) {
        for (JsonNode item : items) {
            if (item.get("id").asLong() == departmentId) {
                return item.get("memberCount").asLong();
            }
        }
        throw new AssertionError("부서가 목록에 없습니다: " + departmentId);
    }

    private ResultActions create(String token, String name) throws Exception {
        return mvc.perform(post("/api/v1/admin/departments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\"}").header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
