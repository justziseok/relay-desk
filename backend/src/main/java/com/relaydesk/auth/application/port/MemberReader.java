package com.relaydesk.auth.application.port;

import com.relaydesk.auth.application.dto.MemberView;
import com.relaydesk.auth.domain.member.MemberStatus;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;

public interface MemberReader {
    /** id 내림차순으로 읽습니다. departmentId나 status가 null이면 그 조건은 빼고 읽습니다. */
    Slice<MemberView> findForAdmin(Long departmentId, MemberStatus status, KeysetPage page);
}
