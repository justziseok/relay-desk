package com.relaydesk.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.relaydesk.common.error.BusinessException;
import com.relaydesk.common.error.PageError;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CursorCodecTest {
    @Test
    @DisplayName("인코딩한 커서를 되돌리면 같은 id이고, 문서의 예시 커서와 같다")
    void roundTrip() {
        assertThat(CursorCodec.decode(CursorCodec.encode(310L))).isEqualTo(310L);
        assertThat(CursorCodec.encode(119L)).isEqualTo("eyJpZCI6MTE5fQ");
        assertThat(CursorCodec.encode(Long.MAX_VALUE)).doesNotContain("=");
    }

    @Test
    @DisplayName("null과 빈 값은 첫 페이지(null)다")
    void nullAndBlank() {
        assertThat(CursorCodec.encode(null)).isNull();
        assertThat(CursorCodec.decode(null)).isNull();
        assertThat(CursorCodec.decode("  ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"garbage", "!!!not base64!!!", "abc=", "eyJpZCI6MTE5fQ==", "e30"})
    @DisplayName("해석할 수 없는 커서는 INVALID_CURSOR")
    void rejectsGarbage(String cursor) {
        assertInvalid(cursor);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{\"id\":-1}", "{\"id\":0}", "{}", "{\"id\":\"5\"}", "{\"id\":1.5}",
            "{\"id\":99999999999999999999}", "{\"id\":5,\"x\":1}", "[5]", "{\"id\":5}x"})
    @DisplayName("base64는 맞지만 {\"id\":양수}가 아니면 INVALID_CURSOR")
    void rejectsWrongPayload(String payload) {
        assertInvalid(Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8)));
    }

    private static void assertInvalid(String cursor) {
        assertThatThrownBy(() -> CursorCodec.decode(cursor)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(PageError.INVALID_CURSOR);
    }
}
