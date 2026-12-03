package com.hms.service.platform;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FacilityDataExportServiceTest {

    @Test
    void csvQuotesEveryField_escapesQuotes_andDefusesSpreadsheetFormulas() {
        assertThat(FacilityDataExportService.csvLine(List.of("a", "say \"hi\"", "=1+1", "", "-5")))
                .isEqualTo("\"a\",\"say \"\"hi\"\"\",\"'=1+1\",\"\",\"'-5\"\r\n");
    }

    @Test
    void secretColumnsAreRecognised() {
        for (String c : List.of("password", "password_hash", "reset_token", "api_key", "client_secret", "otp_code")) {
            assertThat(FacilityDataExportService.SECRET_COLUMN.matcher(c).matches()).as(c).isTrue();
        }
        for (String c : List.of("name", "content_hash", "phone", "token_version_note".replace("token", "tok"))) {
            assertThat(FacilityDataExportService.SECRET_COLUMN.matcher(c).matches()).as(c).isFalse();
        }
    }

    @Test
    void binaryCellsAreNotDumped() {
        assertThat(FacilityDataExportService.cell(new byte[]{1, 2, 3})).isEqualTo("[binary 3 bytes]");
        assertThat(FacilityDataExportService.cell(null)).isEmpty();
    }

    @Test
    void zipEntryNamesCannotEscapeOrCarryOddCharacters() {
        assertThat(FacilityDataExportService.safeName("../../etc/passwd")).doesNotContain("/").doesNotContain("..");
        assertThat(FacilityDataExportService.safeName("cbc report (1).pdf")).isEqualTo("cbc_report__1_.pdf");
        assertThat(FacilityDataExportService.safeName(null)).isEqualTo("file");
    }
}
