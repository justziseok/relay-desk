package com.relaydesk.auth.domain.department;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DepartmentTest {
    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    @Test
    @DisplayName("이름의 앞뒤 공백은 지우고 저장한다")
    void stripsName() {
        assertThat(Department.create("  백엔드 스터디 ", NOW).getName()).isEqualTo("백엔드 스터디");
    }

    @Test
    @DisplayName("50자는 허용하고 51자는 거절한다")
    void lengthLimit() {
        assertThat(Department.create("a".repeat(50), NOW).getName()).hasSize(50);
        assertThatThrownBy(() -> Department.create("a".repeat(51), NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("비었거나 공백뿐이거나 null이면 거절한다")
    void blankName() {
        assertThatThrownBy(() -> Department.create("", NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Department.create("   ", NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Department.create(null, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("공백을 지운 뒤 길이를 센다")
    void lengthAfterStrip() {
        assertThat(Department.create(" " + "a".repeat(50) + " ", NOW).getName()).hasSize(50);
    }
}
