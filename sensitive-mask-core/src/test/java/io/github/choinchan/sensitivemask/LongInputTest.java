package io.github.choinchan.sensitivemask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * 되짚기 폭발(정규식이 입력 길이의 제곱·지수로 느려지는 일)이 없다는 것을 보인다.
 * 일부러 정규식이 가장 괴로워하는 모양의 2MB 안팎 글을 넣고, 넉넉한 제한 시간(5초) 안에 끝나는지 본다.
 * 선형 시간이면 보통 수십 밀리초에 끝나고, 제곱 시간이면 수 분이 걸려 이 제한을 넘는다.
 */
class LongInputTest {

    private final Masker masker = Masker.defaults();

    static Stream<Arguments> nastyInputs() {
        return Stream.of(
                Arguments.of("digit-dash chain", "1-".repeat(1_000_000)),
                Arguments.of("digit-space chain", "1 ".repeat(1_000_000)),
                Arguments.of("one huge digit run", "0".repeat(2_000_000)),
                Arguments.of("digit run broken by dashes", ("0".repeat(1000) + "-").repeat(2000)),
                Arguments.of("almost cards", "4111 1111 1111 111 ".repeat(100_000)),
                Arguments.of("almost phones", "010-1234-567 ".repeat(160_000)),
                Arguments.of("loose phones", "010 1234-5678 ".repeat(150_000)),
                Arguments.of("almost loose phones", "010-1234567-".repeat(170_000)),
                Arguments.of("at signs", "@".repeat(2_000_000)),
                Arguments.of("a@ pairs", "a@".repeat(1_000_000)),
                Arguments.of("long local part", "a".repeat(1_000_000) + "@" + "b".repeat(1_000_000)),
                Arguments.of("domain labels", "x@" + "a.".repeat(1_000_000)),
                Arguments.of("many near-emails", ("a".repeat(100) + "@" + "b".repeat(300) + " ").repeat(5000)),
                Arguments.of("dots and digits", "1.".repeat(1_000_000)),
                Arguments.of("plus signs", "+82 ".repeat(500_000)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nastyInputs")
    void finishesQuicklyOnPathologicalInput(String name, String input) {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> masker.mask(input));
    }

    @Test
    void largeRealisticLogStillMasksEverySecretInIt() {
        String line = "user 010-1234-5678 paid with 4111 1111 1111 1111 mail a.b@example.com rrn 900101-1234567\n";
        String big = line.repeat(20_000);
        String[] out = new String[1];
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> out[0] = masker.mask(big));
        String expectedLine = "user 010-****-5678 paid with 4111 **** **** 1111 mail a**@example.com rrn 900101-*******\n";
        assertEquals(expectedLine.repeat(20_000), out[0]);
        assertFalse(out[0].contains("1234-5678"));
    }
}
