package com.scp.platform.docx;

import java.io.StringWriter;
import javax.xml.transform.stream.StreamResult;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.convert.out.html.HtmlExporterNG2;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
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

    public String convert(MultipartFile file) {
        try {
            WordprocessingMLPackage wordMLPackage = WordprocessingMLPackage.load(file.getInputStream());
            HTMLSettings htmlSettings = new HTMLSettings();
            StringWriter writer = new StringWriter();
            new HtmlExporterNG2().html(wordMLPackage, new StreamResult(writer), htmlSettings);
            return writer.toString();
        } catch (Exception e) {
            throw new WordConversionException("워드 파일을 HTML로 변환하는 데 실패했습니다. 파일이 손상되었거나 .docx 형식이 아닐 수 있습니다.", e);
        }
    }
}
