package com.relaydesk.usage.domain;

/** 모델 호출 전에 예약할 토큰 수. 한국어는 글자당 토큰이 많아서 넉넉하게 잡고, 정산 때 실제 값으로 맞춥니다. */
public final class TokenEstimatePolicy {
    public static final long MAX_OUTPUT_TOKENS = 2_048;

    private TokenEstimatePolicy() {
    }

    public static long forPrompt(int promptChars) {
        if (promptChars < 0) {
            throw new IllegalArgumentException("글자 수는 0 이상이어야 합니다: " + promptChars);
        }
        return promptChars + MAX_OUTPUT_TOKENS;
    }
}
