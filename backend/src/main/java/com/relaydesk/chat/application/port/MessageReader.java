package com.relaydesk.chat.application.port;

import com.relaydesk.chat.application.dto.MessageView;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;

public interface MessageReader {
    /** 대화의 메시지를 id 내림차순으로 읽습니다. 대화 주인 확인은 호출하는 쪽이 합니다. */
    Slice<MessageView> findByConversation(long conversationId, KeysetPage page);
}
