package com.hms.security;

import com.hms.service.legal.LegalAcceptanceService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LegalAcceptanceGuardFilterTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void exemptPaths() {
        assertThat(LegalAcceptanceGuardFilter.isAlwaysAllowed("/hospital/legal/accept")).isTrue();
        assertThat(LegalAcceptanceGuardFilter.isAlwaysAllowed("/clinic/legal/accept")).isTrue();
        assertThat(LegalAcceptanceGuardFilter.isAlwaysAllowed("/auth/profile")).isTrue();
        assertThat(LegalAcceptanceGuardFilter.isAlwaysAllowed("/login")).isTrue();
        assertThat(LegalAcceptanceGuardFilter.isAlwaysAllowed("/hospital/tickets")).isTrue();
        assertThat(LegalAcceptanceGuardFilter.isAlwaysAllowed("/hospital/patients")).isFalse();
        assertThat(LegalAcceptanceGuardFilter.isAlwaysAllowed("/hospital/legalese")).isFalse();
    }

    private LegalAcceptanceGuardFilter filter(LegalAcceptanceService s) {
        @SuppressWarnings("unchecked")
        ObjectProvider<LegalAcceptanceService> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(s);
        return new LegalAcceptanceGuardFilter(p);
    }

    private void signIn(Long hospitalId) {
        UserAuthenticationDetails d = mock(UserAuthenticationDetails.class);
        when(d.getHospitalId()).thenReturn(hospitalId);
        when(d.getUserId()).thenReturn(70L);
        when(d.getRole()).thenReturn("DOCTOR");
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("u", null, java.util.List.of());
        auth.setDetails(d);
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void writeWithOutstandingDocuments_isRefusedWithTheCode() throws Exception {
        LegalAcceptanceService s = mock(LegalAcceptanceService.class);
        when(s.hasPending(anyLong(), anyLong(), any())).thenReturn(true);
        signIn(7L);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/hospital/patients");
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter(s).doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(403);
        assertThat(res.getContentAsString()).contains(LegalAcceptanceGuardFilter.CODE);
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void readsAndAcceptingItself_alwaysPass() throws Exception {
        LegalAcceptanceService s = mock(LegalAcceptanceService.class);
        when(s.hasPending(anyLong(), anyLong(), any())).thenReturn(true);
        signIn(7L);
        for (MockHttpServletRequest req : new MockHttpServletRequest[]{
                new MockHttpServletRequest("GET", "/hospital/patients"),
                new MockHttpServletRequest("POST", "/hospital/legal/accept")}) {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter(s).doFilter(req, res, chain);
            verify(chain).doFilter(any(), any());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void nothingOutstanding_writePasses() throws Exception {
        LegalAcceptanceService s = mock(LegalAcceptanceService.class);
        when(s.hasPending(anyLong(), anyLong(), any())).thenReturn(false);
        signIn(7L);
        FilterChain chain = mock(FilterChain.class);
        filter(s).doFilter(new MockHttpServletRequest("POST", "/hospital/patients"), new MockHttpServletResponse(), chain);
        verify(chain).doFilter(any(), any());
    }
}
