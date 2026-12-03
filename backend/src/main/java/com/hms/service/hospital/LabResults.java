package com.hms.service.hospital;

import com.hms.entity.LabOrder;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Rules shared by inpatient investigations and OPD lab orders, so a result is recorded, corrected
 * and cancelled the same way wherever the test was ordered.
 */
final class LabResults {

    static final String ORDERED = "ORDERED";
    static final String SAMPLE_COLLECTED = "SAMPLE_COLLECTED";
    static final String COMPLETED = "COMPLETED";
    static final String CANCELLED = "CANCELLED";
    static final int MAX_RESULT = 4000;

    private LabResults() {
    }

    /** The result text, trimmed; refuses a cancelled test, an empty result or an over-long one. */
    static String checkedResult(LabOrder o, String result) {
        if (CANCELLED.equals(o.getStatus())) throw new IllegalArgumentException("This test was cancelled");
        String text = result == null ? "" : result.trim();
        if (text.isEmpty()) throw new IllegalArgumentException("Enter the result");
        if (text.length() > MAX_RESULT) {
            throw new IllegalArgumentException("The result is too long (" + MAX_RESULT + " characters at most)");
        }
        return text;
    }

    /** The cancel reason, trimmed and cut to the column; refuses a finished test or a blank reason. */
    static String checkedCancelReason(LabOrder o, String reason) {
        if (COMPLETED.equals(o.getStatus()) || CANCELLED.equals(o.getStatus())) {
            throw new IllegalArgumentException("This test is already " + o.getStatus().toLowerCase(Locale.ROOT));
        }
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Enter why the test is cancelled");
        String r = reason.trim();
        return r.length() > 255 ? r.substring(0, 255) : r;
    }

    static String abbreviate(String s) {
        return s.length() > 80 ? s.substring(0, 80) + "…" : s;
    }

    static Map<String, Object> view(LabOrder o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("publicId", o.getPublicId());
        m.put("testName", o.getTestName());
        m.put("priority", o.getPriority());
        m.put("status", o.getStatus());
        m.put("notes", o.getNotes());
        m.put("orderedBy", o.getOrderedBy());
        m.put("orderedAt", o.getCreatedAt());
        m.put("sampleCollectedAt", o.getSampleCollectedAt());
        m.put("sampleCollectedBy", o.getSampleCollectedBy());
        m.put("resultText", o.getResultText());
        m.put("resultAt", o.getResultAt());
        m.put("resultBy", o.getResultBy());
        m.put("cancelReason", o.getCancelReason());
        m.put("cancelledAt", o.getCancelledAt());
        return m;
    }
}
