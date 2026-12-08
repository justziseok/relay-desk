package com.relaydesk.auth.application;

import com.relaydesk.auth.application.dto.MemberView;
import com.relaydesk.auth.application.dto.ReviewSignUpCommand;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewSignUpUseCase {
    private final MemberRepository members;
    private final Clock clock;

    public ReviewSignUpUseCase(MemberRepository members, Clock clock) {
        this.members = members;
        this.clock = clock;
    }

    /** 두 관리자가 동시에 결정해도 하나만 이기도록 회원 행을 잠그고 PENDING을 확인합니다. */
    @Transactional
    public MemberView execute(ReviewSignUpCommand command) {
        Member member = members.getByIdForUpdate(command.memberId());
        command.scope().ensureCanManage(member);
        member.review(command.decision(), clock.instant());
        return MemberView.from(member);
    }
}
