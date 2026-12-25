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
                // 카드번호: 공백·하이픈·붙여쓰기, 다른 길이(15자리 4-6-5)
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
                Arguments.of("010-12345678", "010-****5678"),
                Arguments.of("0101234-5678", "010****-5678"),
                Arguments.of("010 1234-5678", "010 ****-5678"),
                Arguments.of("+82 1012345678", "+82 10****5678"),
                Arguments.of("+82 10-12345678", "+82 10-****5678"),
                Arguments.of("+82 10 1234-5678", "+82 10 ****-5678"),
                Arguments.of("010-12345678 010-9876-5432", "010-****5678 010-****-5432"),
                Arguments.of("010 1234-5678 4111-1111-1111-1111", "010 ****-5678 4111-****-****-1111"),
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
                "계좌 110123456789",
                "카드 4111.1111.1111.1111",
                "카드 4111 1111-1111 1111",
                "유선 02-123-4567");
    }

    /** 알고 있는 한계: 개인정보가 아닌데 가려지는 모양. */
    static Stream<Arguments> knownFalseAlarms() {
        return Stream.of(
                // 2027-01-27 부터는 밀리초 시각의 앞 7자리가 "18년 1월 1일생"처럼 보이는 때가 있다.
                Arguments.of("epoch 1801011234567", "epoch 180101*******"),
                Arguments.of("운송장 1234-5678-9012", "운송장 ****-****-9012"),
                Arguments.of("사업자 123-45-67890", "사업자 ***-**-*7890"),
                Arguments.of("주문 010-20261225", "주문 010-****1225"),
                Arguments.of("UUID 0f0e0d0c-1234-4567-8901-a0b0c0d0e0f0", "UUID 0f0e0d0c-****-****-8901-a0b0c0d0e0f0"));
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

    static Stream<Arguments> numbersAfterAMobilePrefix() {
        // 011 은 휴대폰 앞자리이면서 은행코드로도 쓰인다. 뒤의 번호는 혼자 있을 때와 똑같이 가려져야 한다.
        String[] numbers = {
                "302-1234-5678-91", "3021-234-567891", "123-456789-01-234", // 계좌
                "4111-1111-1111-1111", "3782-822463-10005",                 // 카드
                "010-1234-5678", "900101-1234567"};
        return Stream.of("011 ", "농협 011 ", "010 ", "+82 10 ", "3 ", "고객\n011 ")
                .flatMap(front -> Stream.of(numbers).map(number -> Arguments.of(front, number)));
    }

    /** 앞의 숫자와 묶어 느슨한 휴대폰 모양으로 보면 계좌·카드번호의 가운데가 드러난다. */
    @ParameterizedTest
    @MethodSource("numbersAfterAMobilePrefix")
    void aMobilePrefixInFrontDoesNotUncoverTheNextNumber(String front, String number) {
        assertEquals(front + masker.mask(number) + " 입금", masker.mask(front + number + " 입금"));
    }

    @Test
    void accountAndCardAfterBankCode011() {
        assertEquals("011 ***-****-**78-91", masker.mask("011 302-1234-5678-91"));
        assertEquals("011 4111-****-****-1111", masker.mask("011 4111-1111-1111-1111"));
        assertEquals("011-9220 **** **** 3399", masker.mask("011-9220 9915 2298 3399"));
    }

    /** 알고 있는 한계: 앞 숫자까지 모두 공백으로 이어지면 휴대폰 모양이 먼저 맞아, 카드번호 뒷부분이 남는다. */
    @Test
    void cardAfterMobilePrefixWithSpacesOnlyIsPartlyMasked() {
        assertEquals("011 **** 1111 1111 1111", masker.mask("011 4111 1111 1111 1111"));
    }

    @Test
    void loosePhoneShapesFollowThePhoneRule() {
        assertEquals("010-12345678", Masker.builder().disable(Masker.Kind.PHONE).build().mask("010-12345678"));
        assertEquals("***-******78", Masker.builder().keep(Masker.Kind.PHONE, 0, 2).build().mask("010-12345678"));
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
