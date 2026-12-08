package com.relaydesk.auth.application.service;

import com.relaydesk.auth.application.dto.MemberView;
import com.relaydesk.auth.application.port.MemberReader;
import com.relaydesk.auth.domain.member.AdminScope;
import com.relaydesk.auth.domain.member.MemberStatus;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminMemberQueryService {
    private final MemberReader reader;

    public AdminMemberQueryService(MemberReader reader) {
        this.reader = reader;
    }

    public Slice<MemberView> list(AdminScope scope, Long departmentId, MemberStatus status, KeysetPage page) {
        return reader.findForAdmin(scope.departmentFilter(departmentId), status, page);
    }
}
