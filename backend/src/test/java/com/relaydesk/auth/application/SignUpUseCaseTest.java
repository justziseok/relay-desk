package com.relaydesk.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.relaydesk.auth.application.dto.SignUpCommand;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.common.error.BusinessException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

class SignUpUseCaseTest {
    private final MemberRepository members = mock(MemberRepository.class);
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final SignUpUseCase useCase = new SignUpUseCase(
            members, departments, passwords, Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));

    @Test
    @DisplayName("같은 이메일 동시 가입으로 유니크 키에 걸려도 EMAIL_TAKEN으로 답한다")
    void concurrentDuplicateIsEmailTaken() {
        when(members.existsByEmail("kim@example.com")).thenReturn(false);
        when(departments.findById(1L)).thenReturn(Optional.of(Department.create("백엔드", Instant.EPOCH)));
        when(passwords.encode("correct-horse")).thenReturn("hash");
        when(members.save(any())).thenThrow(new DataIntegrityViolationException("uk_member_email"));

        assertThatThrownBy(() -> useCase.execute(new SignUpCommand("kim@example.com", "correct-horse", "김", 1L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(AuthError.EMAIL_TAKEN));
    }
}
