package com.scp.platform.pdf;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.StringTemplateResolver;

/**
 * TemplateVersion.html is authored with {{variableName}} placeholders (see PLANNING.md
 * 4.2), so they are rewritten to Thymeleaf's unescaped inline syntax [(${variableName})]
 * before handing the string off to Thymeleaf, keeping the Thymeleaf -> OpenHTMLToPDF
 * pipeline from PLANNING.md section 7 while preserving the author-facing {{...}} syntax.
 */
@Service
public class PdfRenderService {

    private static final Logger log = LoggerFactory.getLogger(PdfRenderService.class);

    private static final Pattern VARIABLE_PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_]+)\\s*}}");

    // docx4j's HtmlExporterNG2 wraps its generated <style> block in the old
    // "hide CSS from ancient browsers" convention: <style><!--...actual CSS...--></style>.
    // Real browsers special-case this and parse the content as CSS regardless, but
    // Thymeleaf's attoparser treats it as a literal HTML comment and chokes on the '--'
    // sequences inside the CSS ("Unfinished block structure <!--/*...*/-->"). Strip just
    // that wrapper — the comment markers serve no purpose today — leaving the CSS intact.
    private static final Pattern STYLE_OPEN_COMMENT = Pattern.compile("(<style[^>]*>)\\s*<!--", Pattern.CASE_INSENSITIVE);
    private static final Pattern STYLE_CLOSE_COMMENT = Pattern.compile("-->\\s*(</style>)", Pattern.CASE_INSENSITIVE);

    // HTML5 void elements (<meta>, <br>, etc.) never need a closing tag and are usually
    // written without a self-closing slash — valid HTML, invalid XML. docx4j's <head>
    // always has a couple of bare <meta ...> tags, which trips OpenHTMLToPDF's strict XML
    // parser ("요소 유형 meta은(는) ... </meta>로 종료되어야 합니다"). Self-close them all.
    // The (?=[\s/>]) lookahead after the tag name is required — without it "col" also
    // matches the start of "colgroup", turning <colgroup> into a bogus self-closed
    // <colgroup />  and orphaning its </colgroup>, which cascades into "table not closed".
    private static final Pattern VOID_ELEMENT = Pattern.compile(
            "<(meta|br|img|hr|link|input|area|base|col|embed|source|track|wbr)(?=[\\s/>])([^>]*?)/?>",
            Pattern.CASE_INSENSITIVE);

    private final TemplateEngine templateEngine;

    public PdfRenderService() {
        StringTemplateResolver resolver = new StringTemplateResolver();
        resolver.setTemplateMode(TemplateMode.HTML);
        this.templateEngine = new TemplateEngine();
        this.templateEngine.setTemplateResolver(resolver);
    }

    public String renderHtml(String rawHtml, Map<String, Object> variables) {
        String sanitized = STYLE_CLOSE_COMMENT.matcher(
                STYLE_OPEN_COMMENT.matcher(rawHtml).replaceAll("$1")).replaceAll("$1");
        // Matcher.replaceAll(Function) still runs the returned string through the same
        // $-templating as the String-replacement overload, so a literal "${...}" in the
        // output must be escaped via quoteReplacement — otherwise Java tries to resolve it
        // as a named-group reference and throws IllegalArgumentException at runtime.
        Matcher matcher = VARIABLE_PLACEHOLDER.matcher(sanitized);
        String thymeleafHtml = matcher.replaceAll(
                match -> Matcher.quoteReplacement("[(${" + match.group(1) + "})]"));
        Context context = new Context();
        context.setVariables(variables);
        return templateEngine.process(thymeleafHtml, context);
    }

    private static final String KOREAN_FONT_FAMILY = "Nanum Gothic";
    private static final String FORCE_KOREAN_FONT_STYLE =
            "<style>* { font-family: '" + KOREAN_FONT_FAMILY + "', sans-serif !important; }</style>";

    /**
     * OpenHTMLToPDF's user-agent stylesheet resolves unstyled text to a built-in Latin-only
     * PDF base-14 font (Times-Roman) — Korean text silently has no glyphs there. Registering
     * Nanum Gothic isn't enough by itself: it only kicks in as a fallback for a font-family
     * that's requested but unavailable, and plain text has no font-family requested at all
     * (nothing to "fall back" from). So a `* { font-family: ... !important }` rule is
     * injected into every rendered document instead, which reliably wins the CSS cascade
     * over both the UA default and any inline font-family the source HTML/docx4j output
     * already carries (an author-stylesheet !important rule beats a plain inline style).
     * Uses a static-weight TTF, not a variable font — PDFBox resolved a variable font's
     * default named instance to Thin (100) rather than Regular (400) here.
     */
    public byte[] renderPdf(String renderedHtml) {
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.useFont(
                    () -> getClass().getResourceAsStream("/fonts/NanumGothic-Regular.ttf"),
                    KOREAN_FONT_FAMILY, 400, FontStyle.NORMAL, true);
            // Function-based replaceAll, not a "<$1$2 />" template string — group(2) is
            // arbitrary attribute text that may itself contain '$', which a literal
            // backreference template would misinterpret (see VARIABLE_PLACEHOLDER above).
            String xmlSafeHtml = VOID_ELEMENT.matcher(ensureSingleRootDocument(renderedHtml))
                    .replaceAll(match -> Matcher.quoteReplacement("<" + match.group(1) + match.group(2) + " />"));
            builder.withHtmlContent(xmlSafeHtml, null);
            builder.toStream(outputStream);
            builder.run();
            return outputStream.toByteArray();
        } catch (Exception e) {
            log.error("PDF 렌더링 실패", e);
            throw new PdfRenderException("PDF 생성에 실패했습니다.", e);
        }
    }

    /**
     * OpenHTMLToPDF parses content as strict XML, which requires exactly one root element.
     * Templates are typically authored as a bare content fragment (e.g. two sibling <p>
     * tags with no wrapper) since that's what naturally comes out of typing raw HTML or
     * uploading a .docx — wrapping in <html><head><style>...</style></head><body> here means
     * authors don't need to think about full-document structure. If the content already has
     * a <head>, the font-forcing style is inserted there instead of wrapping.
     */
    private String ensureSingleRootDocument(String html) {
        int headEnd = indexOfTagEnd(html, "<head");
        if (headEnd >= 0) {
            return html.substring(0, headEnd) + FORCE_KOREAN_FONT_STYLE + html.substring(headEnd);
        }
        int htmlEnd = indexOfTagEnd(html, "<html");
        if (htmlEnd >= 0) {
            return html.substring(0, htmlEnd) + "<head>" + FORCE_KOREAN_FONT_STYLE + "</head>" + html.substring(htmlEnd);
        }
        return "<html><head>" + FORCE_KOREAN_FONT_STYLE + "</head><body>" + html + "</body></html>";
    }

    /** Index right after the '>' that closes the named opening tag, or -1 if the tag isn't present. */
    private int indexOfTagEnd(String html, String tagStart) {
        int start = indexOfIgnoreCase(html, tagStart);
        if (start < 0) {
            return -1;
        }
        int close = html.indexOf('>', start);
        return close < 0 ? -1 : close + 1;
    }

    private int indexOfIgnoreCase(String haystack, String needle) {
        return haystack.toLowerCase().indexOf(needle.toLowerCase());
    }
}
