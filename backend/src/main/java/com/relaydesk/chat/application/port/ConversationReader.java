package com.relaydesk.chat.application.port;

import com.relaydesk.chat.application.dto.ConversationSummary;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;

public interface ConversationReader {
    /** 지우지 않은 내 대화를 id 내림차순으로 읽습니다. */
    Slice<ConversationSummary> findVisible(long memberId, KeysetPage page);
}
