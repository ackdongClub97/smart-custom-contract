package com.scp.platform.pdf;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

    private static final Pattern VARIABLE_PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_]+)\\s*}}");

    private final TemplateEngine templateEngine;

    public PdfRenderService() {
        StringTemplateResolver resolver = new StringTemplateResolver();
        resolver.setTemplateMode(TemplateMode.HTML);
        this.templateEngine = new TemplateEngine();
        this.templateEngine.setTemplateResolver(resolver);
    }

    public String renderHtml(String rawHtml, Map<String, Object> variables) {
        // Matcher.replaceAll(Function) still runs the returned string through the same
        // $-templating as the String-replacement overload, so a literal "${...}" in the
        // output must be escaped via quoteReplacement — otherwise Java tries to resolve it
        // as a named-group reference and throws IllegalArgumentException at runtime.
        Matcher matcher = VARIABLE_PLACEHOLDER.matcher(rawHtml);
        String thymeleafHtml = matcher.replaceAll(
                match -> Matcher.quoteReplacement("[(${" + match.group(1) + "})]"));
        Context context = new Context();
        context.setVariables(variables);
        return templateEngine.process(thymeleafHtml, context);
    }

    public byte[] renderPdf(String renderedHtml) {
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(ensureSingleRootDocument(renderedHtml), null);
            builder.toStream(outputStream);
            builder.run();
            return outputStream.toByteArray();
        } catch (Exception e) {
            throw new PdfRenderException("PDF 생성에 실패했습니다.", e);
        }
    }

    /**
     * OpenHTMLToPDF parses content as strict XML, which requires exactly one root element.
     * Templates are typically authored as a bare content fragment (e.g. two sibling <p>
     * tags with no wrapper) since that's what naturally comes out of typing raw HTML or
     * uploading a .docx — wrapping in <html><body> here means authors don't need to think
     * about full-document structure. Left alone if already a full document.
     */
    private String ensureSingleRootDocument(String html) {
        if (html.stripLeading().regionMatches(true, 0, "<html", 0, 5)) {
            return html;
        }
        return "<html><body>" + html + "</body></html>";
    }
}
