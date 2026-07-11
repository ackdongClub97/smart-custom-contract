package com.scp.platform.docx;

import java.io.StringWriter;
import javax.xml.transform.stream.StreamResult;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.convert.out.html.HtmlExporterNG2;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.Style;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Converts an uploaded Word (.docx) file to an HTML string using docx4j, so an EDITOR can
 * author a contract template in Word instead of typing raw HTML (see PLANNING.md 3.1
 * "템플릿 설계"). Any {{variableName}} placeholder typed as plain text in the document
 * survives the conversion as literal text, so PdfRenderService's existing regex
 * substitution picks it up unchanged — no special handling needed here for variables.
 */
@Component
public class WordToHtmlConverter {

    private static final Logger log = LoggerFactory.getLogger(WordToHtmlConverter.class);

    public String convert(MultipartFile file) {
        try {
            WordprocessingMLPackage wordMLPackage = WordprocessingMLPackage.load(file.getInputStream());
            ensureNormalStyleExists(wordMLPackage);
            HTMLSettings htmlSettings = new HTMLSettings();
            StringWriter writer = new StringWriter();
            new HtmlExporterNG2().html(wordMLPackage, new StreamResult(writer), htmlSettings);
            return writer.toString();
        } catch (Exception e) {
            log.error("워드 파일 변환 실패: filename={}", file.getOriginalFilename(), e);
            throw new WordConversionException("워드 파일을 HTML로 변환하는 데 실패했습니다. 파일이 손상되었거나 .docx 형식이 아닐 수 있습니다.", e);
        }
    }

    /**
     * Some .docx files (notably ones saved from 한글/HWP or other non-MS-Word tools)
     * reference a "Normal" base style from styles.xml (e.g. every heading is
     * w:basedOn="Normal") without ever defining it. Word itself tolerates this by falling
     * back to docDefaults, but docx4j's table-cell style preprocessing
     * (ParagraphStylesInTableFix) doesn't and throws a NullPointerException on
     * Style.getPPr() when the document also contains a table. Defining a minimal Normal
     * style up front — exactly what real-world .docx files are implicitly assumed to have —
     * fixes this at the root rather than working around docx4j's specific crash site.
     */
    private void ensureNormalStyleExists(WordprocessingMLPackage wordMLPackage) {
        StyleDefinitionsPart stylesPart = wordMLPackage.getMainDocumentPart().getStyleDefinitionsPart();
        if (stylesPart == null || stylesPart.getStyleById("Normal") != null) {
            return;
        }
        ObjectFactory factory = Context.getWmlObjectFactory();
        Style normal = factory.createStyle();
        normal.setType("paragraph");
        normal.setStyleId("Normal");
        normal.setDefault(true);
        Style.Name name = factory.createStyleName();
        name.setVal("Normal");
        normal.setName(name);
        stylesPart.getJaxbElement().getStyle().add(normal);
    }
}
