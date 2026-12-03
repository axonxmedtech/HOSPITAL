package com.hms.service.hospital.privacy;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The grievance officer's email check: plain code, no regex backtracking. */
class PatientNoticeEmailTest {

    @Test
    void acceptsOrdinaryAddresses() {
        assertThat(PatientNoticeService.looksLikeEmail("officer@hospital.in")).isTrue();
        assertThat(PatientNoticeService.looksLikeEmail("a.b+c@mail.co.in")).isTrue();
    }

    @Test
    void rejectsMalformedOnes() {
        for (String bad : new String[]{"", "no-at.in", "@hospital.in", "a@b", "a@.in", "a@b.", "a@b..in",
                "a b@c.in", "a@b@c.in"}) {
            assertThat(PatientNoticeService.looksLikeEmail(bad)).as(bad).isFalse();
        }
    }

    @Test
    void aVeryLongInputIsHandledInstantly() {
        String huge = "a".repeat(200_000) + "@" + "b.".repeat(100_000) + "in";
        assertThat(PatientNoticeService.looksLikeEmail(huge)).isTrue();
    }
}
