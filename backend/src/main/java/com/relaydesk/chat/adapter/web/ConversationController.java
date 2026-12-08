package com.relaydesk.chat.adapter.web;

import com.relaydesk.chat.adapter.web.dto.ConversationResponse;
import com.relaydesk.chat.adapter.web.dto.CreateConversationRequest;
import com.relaydesk.chat.adapter.web.dto.MessageResponse;
import com.relaydesk.common.web.dto.PageResponse;
import com.relaydesk.chat.application.CreateConversationUseCase;
import com.relaydesk.chat.application.DeleteConversationUseCase;
import com.relaydesk.chat.application.dto.DeleteConversationCommand;
import com.relaydesk.chat.application.service.ConversationQueryService;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.web.CursorCodec;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {
    private final CreateConversationUseCase createConversation;
    private final DeleteConversationUseCase deleteConversation;
    private final ConversationQueryService queries;

    public ConversationController(
            CreateConversationUseCase createConversation, DeleteConversationUseCase deleteConversation,
            ConversationQueryService queries) {
        this.createConversation = createConversation;
        this.deleteConversation = deleteConversation;
        this.queries = queries;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse create(
            @AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) @Valid CreateConversationRequest request) {
        CreateConversationRequest body = request == null ? new CreateConversationRequest(null) : request;
        return ConversationResponse.from(createConversation.execute(body.toCommand(memberId(jwt))));
    }

    @GetMapping
    public PageResponse<ConversationResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String cursor) {
        KeysetPage page = new KeysetPage(CursorCodec.decode(cursor), size);
        return PageResponse.from(queries.list(memberId(jwt), page), ConversationResponse::from);
    }

    @DeleteMapping("/{conversationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long conversationId) {
        deleteConversation.execute(new DeleteConversationCommand(memberId(jwt), conversationId));
    }

    @GetMapping("/{conversationId}/messages")
    public PageResponse<MessageResponse> messages(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long conversationId,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String cursor) {
        KeysetPage page = new KeysetPage(CursorCodec.decode(cursor), size);
        return PageResponse.from(queries.messages(memberId(jwt), conversationId, page), MessageResponse::from);
    }

    private static long memberId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
