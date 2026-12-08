package com.hms.util;

import com.hms.service.import_.ImportFormat;
import com.hms.service.import_.ParsedRow;
import com.hms.service.import_.RowSink;
import com.hms.service.import_.SheetHeader;
import com.hms.service.import_.SpooledUpload;
import com.hms.service.import_.WorkbookParser;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Strict validation and safe streaming row extraction for Excel (.xlsx) uploads.
 * Reuses {@link WorkbookParser} (streaming SAX + zip-bomb protection).
 */
public final class ExcelUploads {

    public static final long MAX_BYTES = 5L * 1024 * 1024; // 5 MB

    private ExcelUploads() {
    }

    public static void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file was uploaded.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("File is too large. Maximum size is 5 MB.");
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new IllegalArgumentException("Only .xlsx Excel files are allowed.");
        }
        String contentType = file.getContentType();
        if (contentType != null && !isExcelContentType(contentType)) {
            throw new IllegalArgumentException("Only Excel (.xlsx) files are allowed.");
        }
    }

    /**
     * Reads all non-blank rows from the first sheet of an .xlsx file.
     * If row 1 looks like a header starting with "name", it is omitted; otherwise row 1 is
     * included as data so headerless sheets still work.
     */
    public static List<List<String>> readRows(MultipartFile file) throws IOException {
        validate(file);
        List<List<String>> rows = new ArrayList<>();
        try (SpooledUpload upload = SpooledUpload.spool(file.getInputStream())) {
            new WorkbookParser().parse(upload, ImportFormat.XLSX, null, new RowSink() {
                @Override
                public void header(SheetHeader header) {
                    List<String> cols = header.display();
                    if (!cols.isEmpty()) {
                        String first = cols.get(0) == null ? "" : cols.get(0).trim().toLowerCase(Locale.ROOT);
                        if (!first.equals("name")) {
                            rows.add(cols);
                        }
                    }
                }

                @Override
                public boolean row(ParsedRow row) {
                    rows.add(row.values());
                    return true;
                }
            });
        }
        return rows;
    }

    private static boolean isExcelContentType(String contentType) {
        String c = contentType.toLowerCase(Locale.ROOT);
        return c.contains("spreadsheetml")
                || c.equals("application/vnd.ms-excel")
                || c.equals("application/octet-stream")
                || c.equals("application/zip");
    }
}
