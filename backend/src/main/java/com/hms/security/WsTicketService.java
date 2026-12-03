package com.hms.security;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-time tickets for opening the live-update (WebSocket) connection (audit 2.7, owner-approved
 * 2026-12-03).
 *
 * <p>A browser cannot send headers on a WebSocket handshake, so the credential has to travel in
 * the URL — and a URL ends up in access logs, proxy logs and browser history. The login token is
 * valid for hours; a ticket is a random value, good for one handshake within 30 seconds, that
 * stands for the caller's login. A logged ticket is useless a moment later.
 *
 * <p>Held in memory: the backend is one instance by design (docs/deployment/SINGLE_SERVER.md).
 */
@Component
public class WsTicketService {

    static final long TTL_SECONDS = 30;
    private static final int MAX_OPEN = 10_000;

    private record Ticket(String jwt, Instant expiresAt) {}

    private final Map<String, Ticket> open = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public WsTicketService() {
        this(Clock.systemUTC());
    }

    WsTicketService(Clock clock) {
        this.clock = clock;
    }

    /** A new ticket standing for this (already authenticated) login token. */
    public String issue(String jwt) {
        if (jwt == null || jwt.isBlank()) throw new IllegalArgumentException("Login required");
        purgeExpired();
        if (open.size() >= MAX_OPEN) throw new IllegalStateException("Too many pending live-update connections");
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        open.put(ticket, new Ticket(jwt, clock.instant().plusSeconds(TTL_SECONDS)));
        return ticket;
    }

    /** The login token behind a ticket, once: a used, unknown or expired ticket answers null. */
    public String redeem(String ticket) {
        if (ticket == null || ticket.isBlank()) return null;
        Ticket t = open.remove(ticket);
        if (t == null || clock.instant().isAfter(t.expiresAt())) return null;
        return t.jwt();
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        open.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
    }
}
