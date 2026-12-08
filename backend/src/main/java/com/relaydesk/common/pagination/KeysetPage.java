package com.relaydesk.common.pagination;

/** id 내림차순 키셋 요청입니다. beforeId가 null이면 첫 페이지이고, 아니면 id가 beforeId보다 작은 행만 봅니다. */
public record KeysetPage(Long beforeId, int size) {
    public static final int MAX_SIZE = 100;

    public KeysetPage {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("size는 1~" + MAX_SIZE + "이어야 합니다");
        }
    }
}
