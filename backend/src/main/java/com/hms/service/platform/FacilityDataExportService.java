package com.hms.service.platform;

import com.hms.entity.Hospital;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSetMetaData;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Everything one facility has in the system, as a ZIP of CSV files — the exit export the Data
 * Processing Agreement promises (§11) and the data-portability answer for a facility.
 *
 * <p>Driven by {@link TenantTables}, the same registry the facility purge uses, so a table holding
 * a facility's rows cannot be forgotten (TenantTablesFenceTest fails the build for an undeclared
 * table). A table the registry gives no predicate for is reached through its parent column
 * (patient, admission, import batch); anything still unreachable is listed in README.txt, never
 * silently dropped. Secret columns (passwords, tokens, keys) are left out. Uploaded document files
 * are included under documents/ (optional).
 *
 * <p>Table names come only from the static registry, never from the request. Runs in one
 * read-only REPEATABLE READ transaction, so the files are one consistent snapshot.
 */
@Service
public class FacilityDataExportService {

    static final Pattern SECRET_COLUMN = Pattern.compile("(?i).*(password|secret|token|api_key|apikey|otp|private_key).*");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate snapshot;
    private final com.hms.service.storage.ClinicalDocumentStorage documentStorage;

    public FacilityDataExportService(JdbcTemplate jdbc, PlatformTransactionManager txManager,
                                     com.hms.service.storage.ClinicalDocumentStorage documentStorage) {
        this.jdbc = jdbc;
        this.documentStorage = documentStorage;
        this.snapshot = new TransactionTemplate(txManager);
        this.snapshot.setReadOnly(true);
        this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    /** Writes the ZIP for this facility to {@code out}. Returns rows per table (for the audit). */
    public Map<String, Integer> export(Hospital hospital, String requestedBy, OutputStream out) {
        return export(hospital, requestedBy, out, true);
    }

    /** As {@link #export(Hospital, String, OutputStream)}; {@code withFiles} adds the uploaded documents. */
    public Map<String, Integer> export(Hospital hospital, String requestedBy, OutputStream out, boolean withFiles) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        List<String> skipped = new ArrayList<>();
        List<String> missingFiles = new ArrayList<>();
        snapshot.executeWithoutResult(status -> {
            try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
                Set<String> existing = existingTables();
                writeTable(zip, "hospitals", "id = ?", 1, hospital.getId(), counts);
                for (TenantTables.TenantTable t : TenantTables.all()) {
                    exportTable(zip, t, existing, hospital.getId(), counts, skipped);
                }
                if (withFiles && existing.contains("patient_documents")) {
                    counts.put("documents/ (files)", writeDocuments(zip, hospital.getId(), missingFiles));
                }
                zip.putNextEntry(new ZipEntry("README.txt"));
                Writer w = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
                w.write(readme(hospital, requestedBy, counts, skipped, missingFiles, withFiles));
                w.flush();
                zip.closeEntry();
                zip.finish();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return counts;
    }

    /**
     * One registry table into the ZIP, or a line in {@code skipped} saying why not: not in this
     * database, or no way to reach the facility's rows.
     */
    private void exportTable(ZipOutputStream zip, TenantTables.TenantTable t, Set<String> existing, Long hospitalId,
                             Map<String, Integer> counts, List<String> skipped) {
        if (t.ownership() == TenantTables.Ownership.GLOBAL || "hospitals".equals(t.table())) return;
        if (!existing.contains(t.table())) {
            skipped.add(t.table() + " (not in this database)");
            return;
        }
        String where = t.where();
        int binds = t.binds();
        if (where == null || where.isBlank()) {
            where = parentPredicate(t.table());
            binds = 1;
        }
        if (where == null) {
            skipped.add(t.table() + " (no facility key)");
            return;
        }
        writeTable(zip, t.table(), where, binds, hospitalId, counts);
    }

    private void writeTable(ZipOutputStream zip, String table, String where, int binds, Long hospitalId,
                            Map<String, Integer> counts) {
        Object[] args = new Object[binds];
        java.util.Arrays.fill(args, hospitalId);
        int[] rows = {0};
        try {
            zip.putNextEntry(new ZipEntry(table + ".csv"));
            Writer w = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
            List<Integer> keep = new ArrayList<>();
            jdbc.query("SELECT * FROM " + table + " WHERE " + where, rs -> {
                try {
                    if (rows[0] == 0) {
                        ResultSetMetaData md = rs.getMetaData();
                        List<String> header = new ArrayList<>();
                        for (int c = 1; c <= md.getColumnCount(); c++) {
                            String name = md.getColumnLabel(c).toLowerCase(Locale.ROOT);
                            if (SECRET_COLUMN.matcher(name).matches()) continue;
                            keep.add(c);
                            header.add(name);
                        }
                        w.write(csvLine(header));
                    }
                    List<String> values = new ArrayList<>(keep.size());
                    for (int c : keep) values.add(cell(rs.getObject(c)));
                    w.write(csvLine(values));
                    rows[0]++;
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, args);
            w.flush();
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        counts.put(table, rows[0]);
    }

    /**
     * The uploaded files themselves (reports, scans), as documents/{publicId}_{name}. A file that
     * cannot be read is listed in README.txt rather than failing the whole export.
     */
    private int writeDocuments(ZipOutputStream zip, Long hospitalId, List<String> missing) throws IOException {
        List<Map<String, Object>> docs = jdbc.queryForList(
                "SELECT public_id, original_file_name, storage_key FROM patient_documents WHERE hospital_id = ?", hospitalId);
        int written = 0;
        for (Map<String, Object> d : docs) {
            String publicId = String.valueOf(d.get("public_id"));
            String key = String.valueOf(d.get("storage_key"));
            String name = "documents/" + safeName(publicId) + "_" + safeName(String.valueOf(d.get("original_file_name")));
            try (java.io.InputStream in = documentStorage.load(key)) {
                zip.putNextEntry(new ZipEntry(name));
                in.transferTo(zip);
                zip.closeEntry();
                written++;
            } catch (IOException | RuntimeException e) {
                missing.add(publicId + " (" + d.get("original_file_name") + ")");
            }
        }
        return written;
    }

    /** A ZIP entry name that is a plain file name: no paths, no traversal, no odd characters. */
    static String safeName(String s) {
        String v = s == null ? "file" : s.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("\\.{2,}", "_");
        if (v.isBlank()) return "file";
        return v.substring(Math.max(0, v.length() - 120));
    }

    /** For a table the registry gives no predicate for: reach the facility through a parent column. */
    private String parentPredicate(String table) {
        Set<String> cols = columns(table);
        if (cols.contains("hospital_id")) return "hospital_id = ?";
        if (cols.contains("patient_id")) return "patient_id IN (SELECT id FROM patients WHERE hospital_id = ?)";
        if (cols.contains("ipd_admission_id")) return "ipd_admission_id IN (SELECT id FROM ipd_admission WHERE hospital_id = ?)";
        if (cols.contains("admission_id")) return "admission_id IN (SELECT id FROM ipd_admission WHERE hospital_id = ?)";
        if (cols.contains("batch_id")) return "batch_id IN (SELECT id FROM import_batches WHERE hospital_id = ?)";
        return null;
    }

    private Set<String> existingTables() {
        return new HashSet<>(jdbc.queryForList(
                "SELECT LOWER(TABLE_NAME) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = SCHEMA()", String.class));
    }

    private Set<String> columns(String table) {
        return new HashSet<>(jdbc.queryForList(
                "SELECT LOWER(COLUMN_NAME) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = SCHEMA() "
                        + "AND LOWER(TABLE_NAME) = ?", String.class, table));
    }

    static String cell(Object v) {
        if (v == null) return "";
        if (v instanceof byte[] b) return "[binary " + b.length + " bytes]";
        if (v instanceof java.sql.Blob) return "[binary]";
        return v.toString();
    }

    /** RFC 4180 line; every field quoted. A leading = + - @ is prefixed with ' so spreadsheets do not run it. */
    static String csvLine(List<String> values) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) b.append(',');
            String v = values.get(i);
            if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) v = "'" + v;
            b.append('"').append(v.replace("\"", "\"\"")).append('"');
        }
        return b.append("\r\n").toString();
    }

    private static String readme(Hospital h, String by, Map<String, Integer> counts, List<String> skipped,
                                 List<String> missingFiles, boolean withFiles) {
        StringBuilder b = new StringBuilder();
        b.append("Data export for ").append(h.getName()).append(" (").append(h.getPublicId()).append(")\r\n");
        b.append("Generated ").append(LocalDateTime.now(ZoneId.systemDefault())).append(" by ").append(by).append("\r\n\r\n");
        b.append("One CSV per table, UTF-8, one consistent snapshot. Password, token and key columns are\r\n");
        b.append("left out. ").append(withFiles
                ? "Uploaded files (patient documents) are in documents/, named by their public_id in\r\n"
                        + "patient_documents.csv.\r\n\r\nRows per table:\r\n"
                : "Uploaded files were not included in this export (patient_documents.csv lists them).\r\n\r\nRows per table:\r\n");
        counts.forEach((t, n) -> b.append("  ").append(t).append(": ").append(n).append("\r\n"));
        if (!missingFiles.isEmpty()) {
            b.append("\r\nUploaded files that could not be read:\r\n");
            missingFiles.forEach(s -> b.append("  ").append(s).append("\r\n"));
        }
        if (!skipped.isEmpty()) {
            b.append("\r\nNot exported:\r\n");
            skipped.forEach(s -> b.append("  ").append(s).append("\r\n"));
        }
        return b.toString();
    }
}
