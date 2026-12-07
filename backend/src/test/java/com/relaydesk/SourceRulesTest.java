package com.relaydesk;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SourceRulesTest {
    private static final int MAX_LINES = 200;

    // 들여쓰기 없이 줄 맨 앞에서 시작하는 선언만 최상위 타입으로 봅니다. 중첩 타입은 들여쓰기가 있습니다
    private static final Pattern TOP_LEVEL_TYPE = Pattern.compile(
            "^(?:(?:public|protected|private|abstract|final|sealed|non-sealed|static|strictfp)\\s+)*"
                    + "(?:class|interface|enum|record|@interface)\\s+(\\w+)",
            Pattern.MULTILINE);

    private static List<Path> sources() throws IOException {
        try (Stream<Path> paths = Files.walk(Path.of("src/main/java"))) {
            return paths.filter(path -> path.toString().endsWith(".java")).toList();
        }
    }

    @Test
    @DisplayName("파일 하나에 최상위 타입 하나, 파일 이름은 타입 이름과 같다")
    void oneTopLevelTypePerFile() throws IOException {
        SoftAssertions softly = new SoftAssertions();
        for (Path file : sources()) {
            List<String> types = TOP_LEVEL_TYPE.matcher(Files.readString(file)).results()
                    .map(match -> match.group(1))
                    .toList();
            String expected = file.getFileName().toString().replace(".java", "");
            softly.assertThat(types).as(file.toString()).hasSizeLessThanOrEqualTo(1);
            if (!types.isEmpty()) {
                softly.assertThat(types.get(0)).as(file.toString()).isEqualTo(expected);
            }
        }
        softly.assertAll();
    }

    @Test
    @DisplayName("파일은 200줄 이하")
    void filesStayShort() throws IOException {
        SoftAssertions softly = new SoftAssertions();
        for (Path file : sources()) {
            softly.assertThat(Files.readAllLines(file)).as(file.toString()).hasSizeLessThanOrEqualTo(MAX_LINES);
        }
        softly.assertAll();
    }
}
