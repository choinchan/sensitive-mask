package io.github.choinchan.sensitivemask.logback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.LoggingEvent;
import io.github.choinchan.sensitivemask.Masker;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

class MaskingPatternLayoutTest {

    private final LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
    private final Logger logger = context.getLogger("mask-test");

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private MaskingPatternLayout layout(String pattern) {
        MaskingPatternLayout layout = new MaskingPatternLayout();
        layout.setContext(context);
        layout.setPattern(pattern);
        layout.start();
        return layout;
    }

    private LoggingEvent event(String message, Throwable error, Object... args) {
        return new LoggingEvent(Logger.class.getName(), logger, Level.INFO, message, error, args);
    }

    @Test
    void masksFormattedMessageArguments() {
        String line = layout("%msg").doLayout(event("phone={} card={}", null, "010-1234-5678", "4111-1111-1111-1111"));
        assertEquals("phone=010-****-5678 card=4111-****-****-1111", line);
    }

    @Test
    void masksMdcValues() {
        MDC.put("userPhone", "010-1234-5678");
        MDC.put("orderNo", "ORD-20241224-0001");
        String line = layout("%msg [%X{userPhone}] [%X{orderNo}]").doLayout(event("hi", null));
        assertEquals("hi [010-****-5678] [ORD-20241224-0001]", line);
    }

    @Test
    void masksExceptionMessageAndWholeCauseChain() {
        Throwable error = new RuntimeException("payment failed for 900101-1234567",
                new IllegalStateException("card 4111111111111111 declined",
                        new IllegalArgumentException("notify a.b@example.com")));
        String line = layout("%msg%n%ex").doLayout(event("failed", error));
        assertTrue(line.contains("Caused by"), line);
        assertTrue(line.contains("900101-*******"), line);
        assertTrue(line.contains("4111********1111"), line);
        assertTrue(line.contains("a**@example.com"), line);
        assertFalse(line.contains("1234567"), line);
        assertFalse(line.contains("11111111"), line);
        assertFalse(line.contains("a.b@"), line);
    }

    /** examples/logback.xml 을 그대로 읽어, 콘솔에 찍힌 글이 가려졌는지 본다. */
    @Test
    void exampleXmlConfigurationMasksConsoleOutput() throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        LoggerContext own = new LoggerContext();
        own.setMDCAdapter(MDC.getMDCAdapter());
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            JoranConfigurator configurator = new JoranConfigurator();
            configurator.setContext(own);
            configurator.doConfigure(Path.of("..", "examples", "logback.xml").toFile());
            own.getLogger("example").error("call {}", "010-1234-5678", new RuntimeException("card 4111111111111111"));
        } finally {
            own.stop();
            System.setOut(original);
        }
        String printed = captured.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("call 010-****-5678"), printed);
        assertTrue(printed.contains("card 4111********1111"), printed);
        assertFalse(printed.contains("010-1234-5678"), printed);
        assertFalse(printed.contains("4111111111111111"), printed);
    }

    @Test
    void leavesOrdinaryNumbersInLogLines() {
        String line = layout("%msg").doLayout(event("order {} took {} ms amount {} at {}", null,
                "ORD-20241224-0001", 1234, "1,234,567", "2024-12-24 10:15:30"));
        assertEquals("order ORD-20241224-0001 took 1234 ms amount 1,234,567 at 2024-12-24 10:15:30", line);
    }

    @Test
    void customMaskerChangesKeptDigits() {
        MaskingPatternLayout layout = new MaskingPatternLayout();
        layout.setContext(context);
        layout.setPattern("%msg");
        layout.setMasker(Masker.builder().keep(Masker.Kind.PHONE, 0, 2).build());
        layout.start();
        assertEquals("***-****-**78", layout.doLayout(event("010-1234-5678", null)));
    }

    @Test
    void disabledListTurnsRulesOff() {
        MaskingPatternLayout layout = new MaskingPatternLayout();
        layout.setContext(context);
        layout.setPattern("%msg");
        layout.setDisabled("phone, email, account");
        layout.start();
        assertEquals("010-1234-5678 x@y.com 4111-****-****-1111",
                layout.doLayout(event("010-1234-5678 x@y.com 4111-1111-1111-1111", null)));
    }
}
