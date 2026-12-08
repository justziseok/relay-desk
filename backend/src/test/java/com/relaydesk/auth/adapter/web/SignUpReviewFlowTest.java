package com.relaydesk.auth.adapter.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.auth.domain.member.MemberRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class SignUpReviewFlowTest extends AdminApiTestBase {
    private record SignedUp(long id, String email) {
    }

    @Test
    @DisplayName("가입 후 같은 부서 DEPT_ADMIN이 승인하면 ACTIVE가 되고 로그인할 수 있다")
    void approveThenLogin() throws Exception {
        long departmentId = newDepartment();
        String deptAdmin = login(newMember(departmentId, MemberRole.DEPT_ADMIN));
        SignedUp member = signUp(departmentId);
        loginRequest(member).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("MEMBER_NOT_APPROVED"));

        act(post("/api/v1/admin/members/{id}/approve", member.id()), deptAdmin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.id()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.approvedAt").isNotEmpty());

        loginRequest(member).andExpect(status().isOk());
    }

    @Test
    @DisplayName("가입 후 ADMIN이 거절하면 로그인은 403 MEMBER_REJECTED다")
    void rejectThenLogin() throws Exception {
        long departmentId = newDepartment();
        String admin = login(newMember(departmentId, MemberRole.ADMIN));
        SignedUp member = signUp(departmentId);

        act(post("/api/v1/admin/members/{id}/reject", member.id()), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectedAt").isNotEmpty());

        loginRequest(member).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("MEMBER_REJECTED"));
    }

    @Test
    @DisplayName("승인 대기 목록에서 승인하거나 거절한 회원이 빠진다")
    void leavesPendingList() throws Exception {
        long departmentId = newDepartment();
        String admin = login(newMember(departmentId, MemberRole.ADMIN));
        long approved = newPendingMember(departmentId);
        long rejected = newPendingMember(departmentId);
        long waiting = newPendingMember(departmentId);

        act(post("/api/v1/admin/members/{id}/approve", approved), admin).andExpect(status().isOk());
        act(post("/api/v1/admin/members/{id}/reject", rejected), admin).andExpect(status().isOk());

        act(get("/api/v1/admin/members?status=PENDING&departmentId=" + departmentId), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(waiting));
    }

    @Test
    @DisplayName("이미 승인되거나 거절된 회원을 다시 결정하면 409 MEMBER_NOT_PENDING이다")
    void reviewTwice() throws Exception {
        long departmentId = newDepartment();
        String admin = login(newMember(departmentId, MemberRole.ADMIN));
        long approved = newPendingMember(departmentId);
        long rejected = newPendingMember(departmentId);
        act(post("/api/v1/admin/members/{id}/approve", approved), admin).andExpect(status().isOk());
        act(post("/api/v1/admin/members/{id}/reject", rejected), admin).andExpect(status().isOk());

        for (long id : new long[] {approved, rejected}) {
            for (String action : new String[] {"approve", "reject"}) {
                act(post("/api/v1/admin/members/{id}/" + action, id), admin)
                        .andExpect(status().isConflict())
                        .andExpect(jsonPath("$.code").value("MEMBER_NOT_PENDING"));
            }
        }
    }

    @Test
    @DisplayName("없는 회원은 404 MEMBER_NOT_FOUND다")
    void unknownMember() throws Exception {
        String admin = login(newMember(newDepartment(), MemberRole.ADMIN));

        act(post("/api/v1/admin/members/{id}/approve", 999_999_999L), admin)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
    }

    @Test
    @DisplayName("DEPT_ADMIN이 다른 부서 회원을 승인하려 하면 404 MEMBER_NOT_FOUND이고 상태는 그대로다")
    void otherDepartment() throws Exception {
        long mine = newDepartment();
        long other = newDepartment();
        String deptAdmin = login(newMember(mine, MemberRole.DEPT_ADMIN));
        String admin = login(newMember(mine, MemberRole.ADMIN));
        long target = newPendingMember(other);

        act(post("/api/v1/admin/members/{id}/approve", target), deptAdmin)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));

        act(get("/api/v1/admin/members?status=PENDING&departmentId=" + other), admin)
                .andExpect(jsonPath("$.items[0].id").value(target));
    }

    @Test
    @DisplayName("MEMBER는 승인과 거절을 부를 수 없다")
    void memberForbidden() throws Exception {
        long departmentId = newDepartment();
        String member = login(newMember(departmentId, MemberRole.MEMBER));
        long target = newPendingMember(departmentId);

        act(post("/api/v1/admin/members/{id}/approve", target), member).andExpect(status().isForbidden());
        act(post("/api/v1/admin/members/{id}/reject", target), member).andExpect(status().isForbidden());
    }

    private SignedUp signUp(long departmentId) throws Exception {
        String email = "s-" + System.nanoTime() + "@example.com";
        String body = mvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\",\"name\":\"신규\",\"departmentId\":%d}"
                                .formatted(email, PASSWORD, departmentId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new SignedUp(json.readTree(body).get("memberId").asLong(), email);
    }

    private ResultActions loginRequest(SignedUp member) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(member.email(), PASSWORD)));
    }

    private ResultActions act(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            String token) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }
}
