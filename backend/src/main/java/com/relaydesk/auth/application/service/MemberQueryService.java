package com.relaydesk.auth.application.service;

import com.relaydesk.auth.application.dto.MemberProfile;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MemberQueryService {
    private final MemberRepository members;
    private final DepartmentRepository departments;

    public MemberQueryService(MemberRepository members, DepartmentRepository departments) {
        this.members = members;
        this.departments = departments;
    }

    public MemberProfile getProfile(long memberId) {
        Member member = members.getById(memberId);
        Department department = departments.getById(member.getDepartmentId());
        return new MemberProfile(member.getId(), member.getEmail(), member.getName(), member.getRole(),
                department.getId(), department.getName());
    }
}
