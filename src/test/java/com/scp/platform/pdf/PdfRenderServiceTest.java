package com.scp.platform.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Regression coverage for a bug that only surfaced at runtime, never at compile time:
 * Matcher.replaceAll(Function) still runs its returned string through $-templating, so a
 * literal "${...}" in the replacement threw IllegalArgumentException until quoteReplacement
 * was added. Variable VALUES containing "$" or "{" are exercised here too, since those flow
 * through the same substitution path and could reintroduce the same class of bug.
 */
class PdfRenderServiceTest {

    private final PdfRenderService service = new PdfRenderService();

    @Test
    void substitutesASingleVariable() {
        String result = service.renderHtml("<p>{{name}}</p>", Map.of("name", "홍길동"));
        assertThat(result).contains("홍길동").doesNotContain("{{name}}");
    }

    @Test
    void substitutesMultipleVariablesIndependently() {
        String html = "<p>{{companyName}} / {{price}} / {{contractDate}}</p>";
        String result = service.renderHtml(html, Map.of(
                "companyName", "삼성전자",
                "price", "1000000",
                "contractDate", "2026-07-09"));

        assertThat(result)
                .contains("삼성전자")
                .contains("1000000")
                .contains("2026-07-09")
                .doesNotContain("{{");
    }

    @Test
    void variableValueContainingLiteralDollarSignDoesNotThrow() {
        // The exact shape of bug this class exists to catch: a "$" (or "${") in data
        // previously blew up during the {{...}} -> [(${...})] rewrite step.
        assertThatCode(() -> service.renderHtml("<p>{{amount}}</p>", Map.of("amount", "$1,000")))
                .doesNotThrowAnyException();

        String result = service.renderHtml("<p>{{amount}}</p>", Map.of("amount", "$1,000"));
        assertThat(result).contains("$1,000");
    }

    @Test
    void variableValueContainingCurlyBracesDoesNotThrow() {
        assertThatCode(() -> service.renderHtml("<p>{{note}}</p>", Map.of("note", "{escaped}")))
                .doesNotThrowAnyException();
    }

    @Test
    void plainHtmlWithoutPlaceholdersPassesThroughUnchanged() {
        String result = service.renderHtml("<p>고정 문구입니다</p>", Map.of());
        assertThat(result).contains("고정 문구입니다");
    }

    @Test
    void missingVariableRendersWithoutThrowing() {
        assertThatCode(() -> service.renderHtml("<p>{{undefinedVar}}</p>", Map.of()))
                .doesNotThrowAnyException();
    }

    @Test
    void renderedHtmlCanBeConvertedToNonEmptyPdfBytes() {
        String html = service.renderHtml("<p>{{name}}</p>", Map.of("name", "테스트"));
        byte[] pdf = service.renderPdf(html);

        assertThat(pdf).isNotEmpty();
        // %PDF is the standard magic header for a PDF file.
        assertThat(new String(pdf, 0, 4, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    }
}
