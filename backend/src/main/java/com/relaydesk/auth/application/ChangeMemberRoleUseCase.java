package com.relaydesk.auth.application;

import com.relaydesk.auth.application.dto.ChangeMemberRoleCommand;
import com.relaydesk.auth.application.dto.MemberView;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChangeMemberRoleUseCase {
    private final MemberRepository members;

    public ChangeMemberRoleUseCase(MemberRepository members) {
        this.members = members;
    }

    @Transactional
    public MemberView execute(ChangeMemberRoleCommand command) {
        Member member = members.getByIdForUpdate(command.memberId());
        member.changeRole(command.role(), command.changedBy());
        return MemberView.from(member);
    }
}
