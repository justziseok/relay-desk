package com.relaydesk.common.web.dto;

import java.util.List;
import java.util.function.Function;

/** 페이지를 나누지 않는 목록 응답입니다. */
public record ItemsResponse<T>(List<T> items) {
    public static <S, T> ItemsResponse<T> from(List<S> source, Function<S, T> mapper) {
        return new ItemsResponse<>(source.stream().map(mapper).toList());
    }
}
