package com.relaydesk.common.web;

import com.relaydesk.common.error.BusinessException;
import com.relaydesk.common.error.PageError;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 키셋 커서를 {"id":N}을 base64url(패딩 없음)로 감싼 문자열로 바꿉니다. 해석하지 못하면 INVALID_CURSOR입니다. */
public final class CursorCodec {
    private static final Pattern FORMAT = Pattern.compile("[{]\"id\":(\\d{1,18})[}]");

    private CursorCodec() {
    }

    public static String encode(Long id) {
        if (id == null) {
            return null;
        }
        String json = "{\"id\":" + id + "}";
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    public static Long decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String json = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            Matcher matcher = FORMAT.matcher(json);
            if (matcher.matches()) {
                long id = Long.parseLong(matcher.group(1));
                if (id > 0 && encode(id).equals(cursor)) { // 패딩이나 앞자리 0이 붙은 변형은 받지 않습니다
                    return id;
                }
            }
        } catch (IllegalArgumentException e) {
            // 아래에서 INVALID_CURSOR로 답합니다
        }
        throw new BusinessException(PageError.INVALID_CURSOR);
    }
}
