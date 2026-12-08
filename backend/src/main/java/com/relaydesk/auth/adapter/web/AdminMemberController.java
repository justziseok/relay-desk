package com.relaydesk.auth.adapter.web;

import com.relaydesk.auth.adapter.web.dto.AdminMemberResponse;
import com.relaydesk.auth.adapter.web.dto.ChangeDepartmentRequest;
import com.relaydesk.auth.adapter.web.dto.ChangeRoleRequest;
import com.relaydesk.auth.application.ChangeMemberDepartmentUseCase;
import com.relaydesk.auth.application.ChangeMemberRoleUseCase;
import com.relaydesk.auth.application.ReviewSignUpUseCase;
import com.relaydesk.auth.application.dto.ReviewSignUpCommand;
import com.relaydesk.auth.application.service.AdminMemberQueryService;
import com.relaydesk.auth.domain.member.AdminScope;
import com.relaydesk.auth.domain.member.MemberRole;
import com.relaydesk.auth.domain.member.MemberStatus;
import com.relaydesk.auth.domain.member.SignUpDecision;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.web.CursorCodec;
import com.relaydesk.common.web.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/members")
public class AdminMemberController {
    private final AdminMemberQueryService queries;
    private final ChangeMemberRoleUseCase changeMemberRole;
    private final ReviewSignUpUseCase reviewSignUp;
    private final ChangeMemberDepartmentUseCase changeMemberDepartment;

    public AdminMemberController(
            AdminMemberQueryService queries, ChangeMemberRoleUseCase changeMemberRole,
            ReviewSignUpUseCase reviewSignUp, ChangeMemberDepartmentUseCase changeMemberDepartment) {
        this.queries = queries;
        this.changeMemberRole = changeMemberRole;
        this.reviewSignUp = reviewSignUp;
        this.changeMemberDepartment = changeMemberDepartment;
    }

    @GetMapping
    public PageResponse<AdminMemberResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) MemberStatus status,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String cursor) {
        KeysetPage page = new KeysetPage(CursorCodec.decode(cursor), size);
        return PageResponse.from(queries.list(scope(jwt), departmentId, status, page), AdminMemberResponse::from);
    }

    @PatchMapping("/{memberId}/role")
    public AdminMemberResponse changeRole(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long memberId, @RequestBody @Valid ChangeRoleRequest request) {
        return AdminMemberResponse.from(changeMemberRole.execute(request.toCommand(Long.parseLong(jwt.getSubject()), memberId)));
    }

    @PatchMapping("/{memberId}/department")
    public AdminMemberResponse changeDepartment(
            @PathVariable long memberId, @RequestBody @Valid ChangeDepartmentRequest request) {
        return AdminMemberResponse.from(changeMemberDepartment.execute(request.toCommand(memberId)));
    }

    @PostMapping("/{memberId}/approve")
    public AdminMemberResponse approve(@AuthenticationPrincipal Jwt jwt, @PathVariable long memberId) {
        return review(jwt, memberId, SignUpDecision.APPROVE);
    }

    @PostMapping("/{memberId}/reject")
    public AdminMemberResponse reject(@AuthenticationPrincipal Jwt jwt, @PathVariable long memberId) {
        return review(jwt, memberId, SignUpDecision.REJECT);
    }

    private AdminMemberResponse review(Jwt jwt, long memberId, SignUpDecision decision) {
        return AdminMemberResponse.from(reviewSignUp.execute(new ReviewSignUpCommand(scope(jwt), memberId, decision)));
    }

    /** 역할과 부서는 요청 값이 아니라 토큰의 클레임으로만 정합니다. */
    private static AdminScope scope(Jwt jwt) {
        return new AdminScope(Long.parseLong(jwt.getSubject()), MemberRole.valueOf(jwt.getClaimAsString("role")),
                ((Number) jwt.getClaim("dept")).longValue());
    }
}
