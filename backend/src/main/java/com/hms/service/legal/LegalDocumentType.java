package com.hms.service.legal;

import java.util.Arrays;
import java.util.Optional;

/**
 * The legal documents the platform publishes, and who has to accept each one.
 *
 * <ul>
 *   <li>FACILITY: accepted once per facility, by a facility admin signing for it (the contract).</li>
 *   <li>USER: accepted by every staff login for themselves.</li>
 *   <li>PUBLIC: published for anyone to read; nobody is asked to accept it.</li>
 * </ul>
 */
public enum LegalDocumentType {
    TERMS_OF_SERVICE("Terms of Service", Audience.FACILITY),
    DATA_PROCESSING_AGREEMENT("Data Processing Agreement", Audience.FACILITY),
    ACCEPTABLE_USE_POLICY("Acceptable Use Policy", Audience.FACILITY),
    STAFF_TERMS("Staff Terms of Use and Confidentiality", Audience.USER),
    PRIVACY_POLICY("Privacy Policy", Audience.USER),
    SUB_PROCESSORS("Sub-processors", Audience.PUBLIC);

    public enum Audience { FACILITY, USER, PUBLIC }

    private final String label;
    private final Audience audience;

    LegalDocumentType(String label, Audience audience) {
        this.label = label;
        this.audience = audience;
    }

    public String label() { return label; }

    public Audience audience() { return audience; }

    public static Optional<LegalDocumentType> parse(String value) {
        if (value == null) return Optional.empty();
        String v = value.trim().toUpperCase().replace('-', '_');
        return Arrays.stream(values()).filter(t -> t.name().equals(v)).findFirst();
    }
}
