package com.relaydesk.auth.application;

import com.relaydesk.auth.application.dto.SignUpCommand;
import com.relaydesk.auth.application.dto.SignUpResult;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.common.error.BusinessException;
import java.time.Clock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SignUpUseCase {
    private final MemberRepository members;
    private final DepartmentRepository departments;
    private final PasswordEncoder passwords;
    private final Clock clock;

    public SignUpUseCase(
            MemberRepository members, DepartmentRepository departments, PasswordEncoder passwords, Clock clock) {
        this.members = members;
        this.departments = departments;
        this.passwords = passwords;
        this.clock = clock;
    }

    @Transactional
    public SignUpResult execute(SignUpCommand command) {
        String email = Member.normalizeEmail(command.email());
        if (members.existsByEmail(email)) {
            throw new BusinessException(AuthError.EMAIL_TAKEN);
        }
        departments.getById(command.departmentId());
        Member member = Member.signUp(
                email, passwords.encode(command.password()), command.name(), command.departmentId(), clock.instant());
        try {
            members.save(member);
        } catch (DataIntegrityViolationException e) {
            // 같은 이메일로 동시에 가입하면 위 확인을 둘 다 통과하고 유니크 키에서 걸립니다
            throw new BusinessException(AuthError.EMAIL_TAKEN);
        }
        return new SignUpResult(member.getId(), member.getStatus());
    }
}
