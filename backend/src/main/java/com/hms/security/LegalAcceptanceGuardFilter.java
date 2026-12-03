package com.hms.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hms.service.legal.LegalAcceptanceService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Holds back changes from a staff user who has not yet accepted the current legal documents
 * (LegalAcceptanceService decides what is outstanding). Mirrors TenantAccessGuardFilter:
 *
 * <ul>
 *   <li>Only writes are refused. Reading always works, so records stay viewable.</li>
 *   <li>Accepting itself, signing in and out, one's own profile, support tickets, notifications
 *       and help are always allowed.</li>
 *   <li>The Super Admin (no tenant) is never affected, and nothing is refused while no document
 *       is published.</li>
 * </ul>
 * The refusal carries {@code code: LEGAL_ACCEPTANCE_REQUIRED}; the frontend opens the acceptance
 * screen on it.
 */
@Component
public class LegalAcceptanceGuardFilter extends OncePerRequestFilter {

    public static final String CODE = "LEGAL_ACCEPTANCE_REQUIRED";

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Pattern TENANT_PREFIX = Pattern.compile("^/(hospital|clinic|pharmacy)(?=/)");
    private static final List<Pattern> ALWAYS_ALLOWED = List.of(
            Pattern.compile("^/legal(/.*)?$"),
            Pattern.compile("^/auth(/.*)?$"),
            Pattern.compile("^/(login|logout)$"),
            Pattern.compile("^/tickets(/.*)?$"),
            Pattern.compile("^/notifications(/.*)?$"),
            Pattern.compile("^/help(/.*)?$"));

    /** Looked up lazily: web-slice tests load filters without services, and must still start. */
    private final ObjectProvider<LegalAcceptanceService> service;
    private final ObjectMapper mapper = new ObjectMapper();

    public LegalAcceptanceGuardFilter(ObjectProvider<LegalAcceptanceService> service) {
        this.service = service;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return READ_METHODS.contains(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        UserAuthenticationDetails who = currentUser();
        LegalAcceptanceService s = service.getIfAvailable();
        if (who != null && who.getHospitalId() != null && s != null
                && !isAlwaysAllowed(pathOf(request))
                && s.hasPending(who.getUserId(), who.getHospitalId(), who.getRole())) {
            refuse(response);
            return;
        }
        chain.doFilter(request, response);
    }

    /** The exemption rule on its own, so it can be tested without servlet plumbing. */
    static boolean isAlwaysAllowed(String path) {
        String p = TENANT_PREFIX.matcher(path).replaceFirst("");
        return ALWAYS_ALLOWED.stream().anyMatch(x -> x.matcher(p).matches());
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        return ctx != null && !ctx.isEmpty() && uri.startsWith(ctx) ? uri.substring(ctx.length()) : uri;
    }

    private static UserAuthenticationDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getDetails() instanceof UserAuthenticationDetails d ? d : null;
    }

    private void refuse(HttpServletResponse response) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", "Please read and accept the updated terms to continue.");
        body.put("message", "Please read and accept the updated terms to continue."); // same fields as every other error (audit 2.4)
        body.put("code", CODE);
        body.put("requestId", com.hms.filter.CorrelationIdFilter.currentId());
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getOutputStream(), body);
    }
}
