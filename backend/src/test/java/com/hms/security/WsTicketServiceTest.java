package com.hms.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Audit 2.7: a WebSocket ticket stands for the login once, for 30 seconds, and is unguessable. */
class WsTicketServiceTest {

    private static final class MovableClock extends Clock {
        Instant now = Instant.parse("2026-12-03T10:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void aTicketWorksOnceAndOnlyForItsLogin() {
        WsTicketService tickets = new WsTicketService(new MovableClock());
        String t = tickets.issue("jwt-A");
        assertThat(t).hasSizeGreaterThanOrEqualTo(40).doesNotContain("jwt-A");
        assertThat(tickets.redeem(t)).isEqualTo("jwt-A");
        assertThat(tickets.redeem(t)).as("a second use is refused").isNull();
    }

    @Test
    void aTicketExpiresAfterThirtySeconds() {
        MovableClock clock = new MovableClock();
        WsTicketService tickets = new WsTicketService(clock);
        String t = tickets.issue("jwt-A");
        clock.now = clock.now.plusSeconds(WsTicketService.TTL_SECONDS + 1);
        assertThat(tickets.redeem(t)).isNull();
    }

    @Test
    void unknownBlankOrMissingTicketsAreRefused() {
        WsTicketService tickets = new WsTicketService(new MovableClock());
        assertThat(tickets.redeem("made-up")).isNull();
        assertThat(tickets.redeem("")).isNull();
        assertThat(tickets.redeem(null)).isNull();
        assertThatThrownBy(() -> tickets.issue(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ticketsAreUnique() {
        WsTicketService tickets = new WsTicketService(new MovableClock());
        assertThat(tickets.issue("a")).isNotEqualTo(tickets.issue("a"));
    }
}
