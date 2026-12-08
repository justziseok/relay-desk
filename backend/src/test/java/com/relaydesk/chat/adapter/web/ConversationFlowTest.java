package com.relaydesk.chat.adapter.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.relaydesk.chat.domain.Message;
import com.relaydesk.chat.domain.MessageRepository;
import com.relaydesk.common.web.CursorCodec;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create",
        "auth.jwt-secret=test-secret-test-secret-test-secret-0123"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Testcontainers
class ConversationFlowTest {
    private static final String PATH = "/api/v1/conversations";

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtEncoder encoder;

    @Autowired
    JsonMapper json;

    @Autowired
    MessageRepository messages;

    // 회원 id는 테스트마다 겹치지 않게 고릅니다. conversation.member_id에는 FK가 없습니다
    long nextMember = 1_000_000L + (System.nanoTime() % 1_000_000L) * 10;

    @Test
    @DisplayName("본문 없이도, 제목과 함께도 대화를 만든다. 제목이 없으면 null")
    void create() throws Exception {
        String token = token(newMember());

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value((Object) null))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        create(token, "{\"title\":\"고객 응대 문구 다듬기\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("고객 응대 문구 다듬기"));
        create(token, "{}").andExpect(status().isCreated()).andExpect(jsonPath("$.title").value((Object) null));
        create(token, "{\"title\":\"" + "가".repeat(100) + "\"}").andExpect(status().isCreated());
    }

    @Test
    @DisplayName("제목 101자는 400 INVALID이고 입력값을 싣지 않는다")
    void titleTooLong() throws Exception {
        create(token(newMember()), "{\"title\":\"" + "나".repeat(101) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("나나나"));
    }

    @Test
    @DisplayName("size가 0, 101, 숫자가 아니면 400 INVALID, 해석할 수 없는 커서는 400 INVALID_CURSOR")
    void invalidPaging() throws Exception {
        String token = token(newMember());

        for (String size : List.of("0", "-1", "101", "abc")) {
            mvc.perform(get(PATH + "?size=" + size).header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID"))
                    .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("abc"));
        }
        mvc.perform(get(PATH + "?size=100").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());
        for (String cursor : List.of("garbage", "e30", CursorCodec.encode(1L) + "x", "eyJpZCI6LTF9")) {
            mvc.perform(get(PATH + "?cursor=" + cursor).header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
        }
        long conversationId = createConversation(token);
        mvc.perform(get(PATH + "/" + conversationId + "/messages?cursor=garbage")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
    }

    @Test
    @DisplayName("토큰 없이 부르면 401")
    void needsToken() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(delete(PATH + "/1")).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/1/messages")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("목록은 내 대화만 id 내림차순으로 보여 준다")
    void listOnlyMine() throws Exception {
        long me = newMember();
        long other = newMember();
        long first = createConversation(token(me));
        createConversation(token(other));
        long second = createConversation(token(me));

        JsonNode page = getJson(PATH, token(me));

        assertThat(ids(page)).containsExactly(second, first);
        assertThat(page.get("nextCursor").isNull()).isTrue();
        assertThat(getJson(PATH, token(newMember())).get("items")).isEmpty();
    }

    @Test
    @DisplayName("5건을 size 2로 읽으면 2, 2, 1건이고 겹치거나 빠지는 항목이 없고 마지막 nextCursor는 null")
    void pageBoundaries() throws Exception {
        String token = token(newMember());
        List<Long> created = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            created.add(createConversation(token));
        }

        JsonNode first = getJson(PATH + "?size=2", token);
        JsonNode second = getJson(PATH + "?size=2&cursor=" + first.get("nextCursor").asString(), token);
        JsonNode third = getJson(PATH + "?size=2&cursor=" + second.get("nextCursor").asString(), token);

        assertThat(ids(first)).hasSize(2);
        assertThat(ids(second)).hasSize(2);
        assertThat(ids(third)).hasSize(1);
        assertThat(third.get("nextCursor").isNull()).isTrue();
        List<Long> all = new ArrayList<>(ids(first));
        all.addAll(ids(second));
        all.addAll(ids(third));
        assertThat(all).containsExactlyElementsOf(created.reversed());
    }

    @Test
    @DisplayName("건수가 정확히 size이면 nextCursor는 null이고, size + 1이면 다음 페이지가 있다")
    void exactlySize() throws Exception {
        String token = token(newMember());
        createConversation(token);
        createConversation(token);

        assertThat(getJson(PATH + "?size=2", token).get("nextCursor").isNull()).isTrue();
        long third = createConversation(token);

        JsonNode page = getJson(PATH + "?size=2", token);
        assertThat(page.get("nextCursor").isNull()).isFalse();
        assertThat(CursorCodec.decode(page.get("nextCursor").asString())).isEqualTo(ids(page).get(1));
        assertThat(ids(page).get(0)).isEqualTo(third);
    }

    @Test
    @DisplayName("지운 대화는 목록과 메시지 조회에서 사라지고, 다시 지우면 404")
    void deleteHidesConversation() throws Exception {
        String token = token(newMember());
        long keep = createConversation(token);
        long gone = createConversation(token);
        seedMessages(gone, 1);

        mvc.perform(delete(PATH + "/" + gone).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());

        assertThat(ids(getJson(PATH, token))).containsExactly(keep);
        notFound(get(PATH + "/" + gone + "/messages").header(HttpHeaders.AUTHORIZATION, token));
        notFound(delete(PATH + "/" + gone).header(HttpHeaders.AUTHORIZATION, token));
    }

    @Test
    @DisplayName("남의 대화와 없는 대화는 세 API 모두 404 CONVERSATION_NOT_FOUND")
    void otherMembersAndMissing() throws Exception {
        long owner = newMember();
        String ownerToken = token(owner);
        String intruder = token(newMember());
        long conversationId = createConversation(ownerToken);
        seedMessages(conversationId, 1);

        notFound(get(PATH + "/" + conversationId + "/messages").header(HttpHeaders.AUTHORIZATION, intruder));
        notFound(delete(PATH + "/" + conversationId).header(HttpHeaders.AUTHORIZATION, intruder));
        notFound(get(PATH + "/" + Long.MAX_VALUE + "/messages").header(HttpHeaders.AUTHORIZATION, intruder));
        notFound(delete(PATH + "/" + Long.MAX_VALUE).header(HttpHeaders.AUTHORIZATION, intruder));
        assertThat(ids(getJson(PATH, intruder))).doesNotContain(conversationId);
        // 남이 지우려 해도 내 대화는 그대로다
        assertThat(ids(getJson(PATH, ownerToken))).contains(conversationId);
        assertThat(getJson(PATH + "/" + conversationId + "/messages", ownerToken).get("items")).hasSize(1);
    }

    @Test
    @DisplayName("메시지는 id 내림차순 키셋으로 읽고 필드가 명세와 같다")
    void messagePaging() throws Exception {
        String token = token(newMember());
        long conversationId = createConversation(token);
        long otherConversation = createConversation(token);
        seedMessages(otherConversation, 2);
        List<Long> seeded = seedMessages(conversationId, 5);

        JsonNode first = getJson(PATH + "/" + conversationId + "/messages?size=2", token);
        JsonNode second = getJson(PATH + "/" + conversationId + "/messages?size=2&cursor="
                + first.get("nextCursor").asString(), token);
        JsonNode third = getJson(PATH + "/" + conversationId + "/messages?size=2&cursor="
                + second.get("nextCursor").asString(), token);

        List<Long> all = new ArrayList<>(ids(first));
        all.addAll(ids(second));
        all.addAll(ids(third));
        assertThat(all).containsExactlyElementsOf(seeded.reversed());
        assertThat(ids(third)).hasSize(1);
        assertThat(third.get("nextCursor").isNull()).isTrue();
        JsonNode assistant = first.get("items").get(1); // 4번째로 넣은 메시지(i=3)는 ASSISTANT
        assertThat(assistant.get("role").asString()).isEqualTo("ASSISTANT");
        assertThat(assistant.get("modelId").asLong()).isEqualTo(2L);
        assertThat(assistant.get("inputTokens").asInt()).isEqualTo(12);
        assertThat(assistant.get("outputTokens").asInt()).isEqualTo(34);
        JsonNode user = first.get("items").get(0); // 마지막으로 넣은 메시지(i=4)는 USER
        assertThat(user.get("role").asString()).isEqualTo("USER");
        assertThat(user.get("modelId").isNull()).isTrue();
        assertThat(user.get("content").asString()).startsWith("마스킹된 본문");
    }

    private List<Long> seedMessages(long conversationId, int count) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Message message = i % 2 == 0
                    ? Message.user(conversationId, "마스킹된 본문 " + i, Instant.now())
                    : Message.assistant(conversationId, 2, "응답 " + i, 12, 34, Instant.now());
            ids.add(messages.save(message).getId());
        }
        return ids;
    }

    private long newMember() {
        return nextMember++;
    }

    private String token(long memberId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().subject(String.valueOf(memberId)).issuedAt(now)
                .expiresAt(now.plusSeconds(600)).claim("role", "MEMBER").claim("dept", 1L).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private ResultActions create(String token, String body) throws Exception {
        return mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long createConversation(String token) throws Exception {
        String body = mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private JsonNode getJson(String url, String token) throws Exception {
        String body = mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private void notFound(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        mvc.perform(request).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONVERSATION_NOT_FOUND"));
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get("id").asLong()));
        return ids;
    }
}
