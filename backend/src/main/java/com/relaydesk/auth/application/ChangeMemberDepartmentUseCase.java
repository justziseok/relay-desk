package com.relaydesk.auth.application;

import com.relaydesk.auth.application.dto.ChangeMemberDepartmentCommand;
import com.relaydesk.auth.application.dto.MemberView;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChangeMemberDepartmentUseCase {
    private final MemberRepository members;
    private final DepartmentRepository departments;

    public ChangeMemberDepartmentUseCase(MemberRepository members, DepartmentRepository departments) {
        this.members = members;
        this.departments = departments;
    }

    @Transactional
    public MemberView execute(ChangeMemberDepartmentCommand command) {
        Member member = members.getByIdForUpdate(command.memberId());
        departments.getById(command.departmentId());
        member.moveTo(command.departmentId());
        return MemberView.from(member);
    }
}
