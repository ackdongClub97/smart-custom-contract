package com.scp.platform.templateversion;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDate;

/** Both optional; null on either side means "open-ended" on that side (see TemplateVersion). */
public record ValidityPeriodUpdateRequest(
        @JsonFormat(pattern = "yyyyMMdd") LocalDate validFrom,
        @JsonFormat(pattern = "yyyyMMdd") LocalDate validTo
) {
}
