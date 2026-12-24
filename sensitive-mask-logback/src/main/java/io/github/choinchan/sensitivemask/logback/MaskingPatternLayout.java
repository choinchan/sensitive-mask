package io.github.choinchan.sensitivemask.logback;

import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.ILoggingEvent;
import io.github.choinchan.sensitivemask.Masker;

/**
 * 패턴 레이아웃이 만든 "한 줄 전체"를 가린다. 메시지·예외 글(원인 사슬 포함)·MDC 값은
 * 패턴에 찍혀 나오는 순간 같은 글자열 안에 있으므로 한 번에 가려진다.
 *
 * <pre>{@code
 * <encoder class="ch.qos.logback.core.encoder.LayoutWrappingEncoder">
 *   <layout class="io.github.choinchan.sensitivemask.logback.MaskingPatternLayout">
 *     <pattern>%d %-5level %logger - %msg [%X{userPhone}]%n%ex</pattern>
 *     <disabled>ACCOUNT</disabled>   <!-- 선택: 끌 규칙 이름을 쉼표로 -->
 *   </layout>
 * </encoder>
 * }</pre>
 */
public class MaskingPatternLayout extends PatternLayout {

    private Masker masker = Masker.defaults();

    /** 코드에서 직접 규칙을 바꿀 때(남길 글자 수 등). */
    public void setMasker(Masker masker) {
        this.masker = masker;
    }

    /** XML 용: 끌 규칙 이름(RRN, CARD, PHONE, ACCOUNT, EMAIL)을 쉼표로. 나머지는 기본 규칙을 쓴다. */
    public void setDisabled(String kinds) {
        Masker.Builder builder = Masker.builder();
        for (String name : kinds.split(",")) {
            if (!name.isBlank()) {
                builder.disable(Masker.Kind.valueOf(name.trim().toUpperCase(java.util.Locale.ROOT)));
            }
        }
        this.masker = builder.build();
    }

    @Override
    public String doLayout(ILoggingEvent event) {
        return masker.mask(super.doLayout(event));
    }
}
