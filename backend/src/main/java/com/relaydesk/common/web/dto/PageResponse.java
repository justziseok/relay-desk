package com.relaydesk.common.web.dto;

import com.relaydesk.common.pagination.Slice;
import com.relaydesk.common.web.CursorCodec;
import java.util.List;
import java.util.function.Function;

public record PageResponse<T>(List<T> items, String nextCursor) {
    public static <S, T> PageResponse<T> from(Slice<S> slice, Function<S, T> mapper) {
        return new PageResponse<>(slice.items().stream().map(mapper).toList(),
                CursorCodec.encode(slice.nextBeforeId()));
    }
}
