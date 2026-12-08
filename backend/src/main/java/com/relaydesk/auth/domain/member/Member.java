package com.relaydesk.auth.domain.member;

import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

/** 가입하면 PENDING이고, 승인(ACTIVE)되어야 로그인할 수 있습니다. 부서는 id로만 참조합니다. */
@Entity
@Table(
        uniqueConstraints = @UniqueConstraint(name = "uk_member_email", columnNames = "email"),
        indexes = {
                @Index(name = "idx_member_department_status", columnList = "department_id, status, id"),
                @Index(name = "idx_member_status", columnList = "status, id")})
public class Member {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private long departmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberRole role;

    @Embedded
    private MemberApproval approval;

    @Column(nullable = false)
    private Instant createdAt;

    protected Member() {
    }

    private Member(String email, String passwordHash, String name, long departmentId, Instant now) {
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.name = name;
        this.departmentId = departmentId;
        this.role = MemberRole.MEMBER;
        this.approval = MemberApproval.pending();
        this.createdAt = now;
    }

    /** passwordHash는 이미 해시한 값입니다. 원문 비밀번호를 받지 않습니다. */
    public static Member signUp(String email, String passwordHash, String name, long departmentId, Instant now) {
        return new Member(email, passwordHash, name, departmentId, now);
    }

    /** 이메일은 대소문자를 구분하지 않으므로 저장과 조회 모두 이 값으로 합니다. */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public void ensureCanLogIn() {
        approval.ensureCanLogIn();
    }

    public void approve(Instant now) {
        approval = approval.approve(now);
    }

    public void reject(Instant now) {
        approval = approval.reject(now);
    }

    public void review(SignUpDecision decision, Instant now) {
        switch (decision) {
            case APPROVE -> approve(now);
            case REJECT -> reject(now);
        }
    }

    public void moveTo(long departmentId) {
        this.departmentId = departmentId;
    }

    /** 마지막 ADMIN이 사라지지 않도록 자기 역할은 바꾸지 못합니다. */
    public void changeRole(MemberRole role, long changedBy) {
        if (Objects.equals(id, changedBy)) {
            throw new BusinessException(AuthError.CANNOT_CHANGE_OWN_ROLE);
        }
        this.role = role;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getName() {
        return name;
    }

    public long getDepartmentId() {
        return departmentId;
    }

    public MemberRole getRole() {
        return role;
    }

    public MemberStatus getStatus() {
        return approval.status();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getApprovedAt() {
        return approval.approvedAt();
    }

    public Instant getRejectedAt() {
        return approval.rejectedAt();
    }
}
