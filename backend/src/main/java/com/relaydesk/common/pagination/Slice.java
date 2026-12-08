package com.relaydesk.common.pagination;

import java.util.List;
import java.util.function.ToLongFunction;

/** 키셋 한 페이지입니다. nextBeforeId가 null이면 마지막 페이지입니다. */
public record Slice<T>(List<T> items, Long nextBeforeId) {
    /** 리더가 size + 1건을 읽어 오면, 남는 한 건이 있을 때만 다음 페이지가 있다고 봅니다. */
    public static <T> Slice<T> of(List<T> fetched, int size, ToLongFunction<T> idOf) {
        if (fetched.size() <= size) {
            return new Slice<>(List.copyOf(fetched), null);
        }
        List<T> items = List.copyOf(fetched.subList(0, size));
        return new Slice<>(items, idOf.applyAsLong(items.get(size - 1)));
    }
}
