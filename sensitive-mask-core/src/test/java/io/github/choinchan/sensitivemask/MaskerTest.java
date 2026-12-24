package io.github.choinchan.sensitivemask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class MaskerTest {

    private final Masker masker = Masker.defaults();

    static Stream<Arguments> shouldMask() {
        return Stream.of(
                // 주민등록번호: 하이픈 있음/없음, 2000년대생
                Arguments.of("주민번호 900101-1234567 확인", "주민번호 900101-******* 확인"),
                Arguments.of("9001011234567", "900101*******"),
                Arguments.of("0504153234567", "050415*******"),
                // 카드번호: 공백·하이픈·붙여쓰기, 다른 길이(15자리 3-6-5)
                Arguments.of("카드 4111 1111 1111 1111 결제", "카드 4111 **** **** 1111 결제"),
                Arguments.of("4111-1111-1111-1111", "4111-****-****-1111"),
                Arguments.of("4111111111111111", "4111********1111"),
                Arguments.of("5555555555554444", "5555********4444"),
                Arguments.of("378282246310005", "3782*******0005"),
                Arguments.of("3782 822463 10005", "3782 ****** *0005"),
                // 휴대폰번호
                Arguments.of("010-1234-5678", "010-****-5678"),
                Arguments.of("01012345678", "010****5678"),
                Arguments.of("010-123-4567", "010-***-4567"),
                Arguments.of("010 1234 5678", "010 **** 5678"),
                Arguments.of("+82 10-1234-5678", "+82 10-****-5678"),
                Arguments.of("+82-10-1234-5678", "+82-10-****-5678"),
                // 메일
                Arguments.of("문의: user@example.com 로", "문의: u***@example.com 로"),
                Arguments.of("a@b.co", "*@b.co"),
                Arguments.of("보냄: first.last+tag@mail.example.co.kr.", "보냄: f*************@mail.example.co.kr."),
                // 계좌번호(하이픈으로 나뉜 모양)
                Arguments.of("계좌 110-123-456789", "계좌 ***-***-**6789"),
                // 한국어 조사가 바로 붙어도 가린다
                Arguments.of("번호는01012345678입니다", "번호는010****5678입니다"),
                // 한 줄에 여러 개
                Arguments.of("a 010-1234-5678, b@x.com, 4111 1111 1111 1111",
                        "a 010-****-5678, *@x.com, 4111 **** **** 1111"),
                Arguments.of("010-1234-5678 010-9999-8888", "010-****-5678 010-****-8888"),
                // 쉼표로 나뉜 표 형식 글
                Arguments.of("kim,4111111111111111,ok", "kim,4111********1111,ok"),
                // 줄바꿈: 줄마다 가린다
                Arguments.of("카드 4111 1111 1111 1111\n전화 010-1234-5678\n",
                        "카드 4111 **** **** 1111\n전화 010-****-5678\n"));
    }

    static Stream<String> mustStayAsIs() {
        return Stream.of(
                "금액 1,234,567,890원",
                "금액 1234567890123.45",
                "날짜 2024-12-24 / 2024.12.24 10:15:30",
                "주문번호 ORD-20241224-0001",
                "번호 2024-12-24-0001",
                "버전 3.11.2 / v10.2.1",
                "서버 192.168.0.1:8080",
                "epoch 1735000000000",
                "13자리 주문번호 1234567890123",
                "UUID 123e4567-e89b-12d3-a456-426614174000",
                "룬 검사 실패 4111111111111112",
                "날짜가 틀린 주민번호 모양 901301-1234567",
                "2월 30일 900230-1234567",
                "날짜가 틀린 붙여쓴 모양 9013011234567",
                "영문자에 붙은 숫자 ab4111111111111111",
                "짧은 숫자 12345 / 0101234",
                "골뱅이만 있는 글 a@b / @home / user@ / x@y.1",
                "");
    }

    /** 알고 있는 한계: 개인정보인데 놓치는 모양. README 의 "못 하는 것"과 같이 고친다. */
    static Stream<String> knownMisses() {
        return Stream.of(
                "010.1234.5678",
                "(010)1234-5678",
                "tel01012345678",
                "900101 1234567",
                "계좌 110123456789");
    }

    /** 알고 있는 한계: 개인정보가 아닌데 가려지는 모양. */
    static Stream<Arguments> knownFalseAlarms() {
        return Stream.of(
                // 2027-01-27 부터는 밀리초 시각의 앞 7자리가 "18년 1월 1일생"처럼 보이는 때가 있다.
                Arguments.of("epoch 1801011234567", "epoch 180101*******"),
                Arguments.of("운송장 1234-5678-9012", "운송장 ****-****-9012"),
                Arguments.of("사업자 123-45-67890", "사업자 ***-**-*7890"));
    }

    @ParameterizedTest
    @MethodSource("knownMisses")
    void knownMissesAreDocumented(String input) {
        assertEquals(input, masker.mask(input));
    }

    @ParameterizedTest
    @MethodSource("knownFalseAlarms")
    void knownFalseAlarmsAreDocumented(String input, String expected) {
        assertEquals(expected, masker.mask(input));
    }

    @ParameterizedTest
    @MethodSource("shouldMask")
    void masks(String input, String expected) {
        assertEquals(expected, masker.mask(input));
    }

    @ParameterizedTest
    @MethodSource("mustStayAsIs")
    void leavesOrdinaryNumbersAlone(String input) {
        assertEquals(input, masker.mask(input));
    }

    @Test
    void nullStaysNull() {
        assertNull(masker.mask(null));
    }

    @Test
    void numberSplitAcrossLinesIsNotJoined() {
        String text = "4111 1111\n1111 1111";
        assertEquals(text, masker.mask(text));
    }

    @Test
    void keepCountsAreConfigurablePerRule() {
        Masker m = Masker.builder()
                .keep(Masker.Kind.CARD, 6, 4)
                .keep(Masker.Kind.PHONE, 0, 2)
                .keep(Masker.Kind.EMAIL, 2, 2)
                .build();
        assertEquals("411111******1111", m.mask("4111111111111111"));
        assertEquals("***-****-**78", m.mask("010-1234-5678"));
        assertEquals("us*****le@example.com", m.mask("userample@example.com"));
    }

    @Test
    void keepLargerThanValue_masksEverything() {
        Masker m = Masker.builder().keep(Masker.Kind.RRN, 13, 0).build();
        assertEquals("******-*******", m.mask("900101-1234567"));
    }

    @Test
    void disabledRuleIsSkipped_andMaskCharCanChange() {
        Masker m = Masker.builder().disable(Masker.Kind.PHONE).disable(Masker.Kind.ACCOUNT).maskChar('#').build();
        assertEquals("010-1234-5678 4111-####-####-1111", m.mask("010-1234-5678 4111-1111-1111-1111"));
    }

    @Test
    void negativeKeepIsRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> Masker.builder().keep(Masker.Kind.CARD, -1, 0));
    }
}
