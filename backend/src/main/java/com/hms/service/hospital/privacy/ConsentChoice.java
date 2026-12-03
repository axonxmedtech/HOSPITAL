package com.hms.service.hospital.privacy;

/**
 * What the front desk chose for a patient's privacy consent.
 *
 * @param status          GIVEN, or PENDING (emergency: consent to be taken later)
 * @param givenBy         PATIENT or GUARDIAN (GIVEN only; GUARDIAN required under 18)
 * @param guardianName    guardian's name (GUARDIAN)
 * @param guardianRelation guardian's relationship to the patient (GUARDIAN)
 * @param method          VERBAL (explained at the desk) or SIGNED_PAPER (printed slip signed)
 * @param language        notice language: EN, HI or MR
 * @param note            optional note (e.g. why consent is pending)
 */
public record ConsentChoice(String status, String givenBy, String guardianName, String guardianRelation,
                            String method, String language, String note) {
}
