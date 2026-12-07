package com.relaydesk.usage.application.dto;

import java.time.YearMonth;

/** 예약한 달을 함께 들고 다녀서, 월이 바뀌는 순간에 응답이 와도 예약한 달로 정산합니다. */
public record Reservation(long memberId, YearMonth month, long tokens) {
}
