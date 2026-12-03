package com.hms.service.legal;

import com.hms.entity.LegalAcceptance;
import com.hms.entity.LegalDocument;
import com.hms.repository.LegalAcceptanceRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LegalAcceptanceServiceTest {

    @Mock LegalDocumentService documentService;
    @Mock LegalAcceptanceRepository acceptances;
    @Mock SecurityContextHelper securityHelper;
    @Mock AuditLogService auditLogService;

    LegalAcceptanceService service;

    static final Long HOSPITAL = 7L;
    static final Long USER = 70L;

    LegalDocument tos = doc(1L, LegalDocumentType.TERMS_OF_SERVICE);
    LegalDocument dpa = doc(2L, LegalDocumentType.DATA_PROCESSING_AGREEMENT);
    LegalDocument staff = doc(3L, LegalDocumentType.STAFF_TERMS);
    LegalDocument privacy = doc(4L, LegalDocumentType.PRIVACY_POLICY);
    LegalDocument subs = doc(5L, LegalDocumentType.SUB_PROCESSORS);

    @BeforeEach
    void setUp() {
        service = new LegalAcceptanceService(documentService, acceptances, securityHelper, auditLogService);
        when(documentService.published()).thenReturn(List.of(tos, dpa, staff, privacy, subs));
        when(securityHelper.getCurrentHospitalId()).thenReturn(HOSPITAL);
        when(securityHelper.getCurrentUserId()).thenReturn(USER);
        when(securityHelper.getCurrentUserEmail()).thenReturn("u@h.test");
        when(acceptances.acceptedByUser(anyLong(), anyCollection())).thenReturn(List.of());
        when(acceptances.acceptedForFacility(anyLong(), anyCollection())).thenReturn(List.of());
    }

    static LegalDocument doc(Long id, LegalDocumentType t) {
        LegalDocument d = new LegalDocument();
        d.setId(id);
        d.setDocType(t.name());
        d.setVersion(1);
        d.setTitle(t.label());
        d.setContent("text of " + t.name());
        d.setContentHash("hash" + id);
        d.setStatus(LegalDocument.PUBLISHED);
        return d;
    }

    private static List<Long> ids(List<LegalDocument> docs) {
        return docs.stream().map(LegalDocument::getId).toList();
    }

    @Test
    void staffMustAcceptOnlyUserDocuments_neverTheFacilityContractOrPublicList() {
        assertThat(ids(service.pendingFor(USER, HOSPITAL, "RECEPTIONIST"))).containsExactly(3L, 4L);
    }

    @Test
    void adminMustAlsoSignTheFacilityContract() {
        assertThat(ids(service.pendingFor(USER, HOSPITAL, "HOSPITAL_ADMIN"))).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    void facilityContractSignedByAnotherAdmin_coversThisAdminToo() {
        when(acceptances.acceptedForFacility(eq(HOSPITAL), anyCollection())).thenReturn(List.of(1L, 2L));
        assertThat(ids(service.pendingFor(USER, HOSPITAL, "HOSPITAL_ADMIN"))).containsExactly(3L, 4L);
    }

    @Test
    void nothingPublished_nothingPending() {
        when(documentService.published()).thenReturn(List.of());
        assertThat(service.pendingFor(USER, HOSPITAL, "HOSPITAL_ADMIN")).isEmpty();
        assertThat(service.hasPending(USER, HOSPITAL, "HOSPITAL_ADMIN")).isFalse();
    }

    @Test
    void superAdminWithoutTenant_isNeverHeldUp() {
        assertThat(service.hasPending(USER, null, "SUPER_ADMIN")).isFalse();
    }

    @Test
    void clearUserIsCachedUntilANewVersionIsPublished() {
        when(acceptances.acceptedByUser(eq(USER), anyCollection())).thenReturn(List.of(3L, 4L));
        when(documentService.generation()).thenReturn(1L);
        assertThat(service.hasPending(USER, HOSPITAL, "DOCTOR")).isFalse();
        assertThat(service.hasPending(USER, HOSPITAL, "DOCTOR")).isFalse();
        verify(acceptances, times(1)).acceptedByUser(eq(USER), anyCollection());

        // A new version is published: the user is checked again and is now outstanding.
        when(documentService.generation()).thenReturn(2L);
        when(acceptances.acceptedByUser(eq(USER), anyCollection())).thenReturn(List.of(3L));
        assertThat(service.hasPending(USER, HOSPITAL, "DOCTOR")).isTrue();
    }

    @Test
    void accept_requiresTheTickBox() {
        when(securityHelper.getCurrentUserRole()).thenReturn("DOCTOR");
        assertThatThrownBy(() -> service.accept(List.of(3L), false, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(acceptances, never()).save(any());
    }

    @Test
    void accept_recordsEvidenceForAStaffUser() {
        when(securityHelper.getCurrentUserRole()).thenReturn("DOCTOR");
        Map<String, Object> out = service.accept(List.of(3L, 4L), true, null, null);

        ArgumentCaptor<LegalAcceptance> saved = ArgumentCaptor.forClass(LegalAcceptance.class);
        verify(acceptances, times(2)).save(saved.capture());
        LegalAcceptance a = saved.getAllValues().get(0);
        assertThat(a.getHospitalId()).isEqualTo(HOSPITAL);
        assertThat(a.getUserId()).isEqualTo(USER);
        assertThat(a.getContentHash()).isEqualTo("hash3");
        assertThat(a.getDocVersion()).isEqualTo(1);
        assertThat(a.getOnBehalfOfFacility()).isFalse();
        assertThat(a.getAcceptedAt()).isNotNull();
        assertThat(out.get("recorded")).isEqualTo(2);
        verify(auditLogService, times(2)).logAction(eq("LEGAL_TERMS_ACCEPTED"), any(), any(), eq(HOSPITAL), any(), any(), any());
    }

    @Test
    void accept_facilityContractNeedsSignatoryNameAndDesignation() {
        when(securityHelper.getCurrentUserRole()).thenReturn("HOSPITAL_ADMIN");
        assertThatThrownBy(() -> service.accept(List.of(1L), true, "", "Director"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.accept(List.of(1L), true, "Asha Rao", null))
                .isInstanceOf(IllegalArgumentException.class);

        service.accept(List.of(1L, 2L), true, "  Asha Rao ", "Director");
        ArgumentCaptor<LegalAcceptance> saved = ArgumentCaptor.forClass(LegalAcceptance.class);
        verify(acceptances, times(2)).save(saved.capture());
        assertThat(saved.getValue().getOnBehalfOfFacility()).isTrue();
        assertThat(saved.getValue().getSignatoryName()).isEqualTo("Asha Rao");
        assertThat(saved.getValue().getSignatoryDesignation()).isEqualTo("Director");
    }

    @Test
    void accept_staffCannotSignTheFacilityContract() {
        when(securityHelper.getCurrentUserRole()).thenReturn("RECEPTIONIST");
        assertThatThrownBy(() -> service.accept(List.of(1L), true, "Ravi", "Clerk"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(acceptances, never()).save(any());
    }

    @Test
    void accept_refusesARetiredOrUnknownVersion() {
        when(securityHelper.getCurrentUserRole()).thenReturn("DOCTOR");
        assertThatThrownBy(() -> service.accept(List.of(99L), true, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("newer version");
    }

    @Test
    void accept_alreadyAcceptedIsSkipped_soARetryIsHarmless() {
        when(securityHelper.getCurrentUserRole()).thenReturn("DOCTOR");
        when(acceptances.acceptedByUser(eq(USER), anyCollection())).thenReturn(List.of(3L, 4L));
        Map<String, Object> out = service.accept(List.of(3L, 4L), true, null, null);
        assertThat(out.get("recorded")).isEqualTo(0);
        verify(acceptances, never()).save(any());
    }

    @Test
    void accept_nonAdminSigningForFacility_isAccessDenied_whenRequiredByRole() {
        // Defence in depth: even if a facility document were in a non-admin's required set, the
        // signing check refuses a non-admin.
        when(securityHelper.getCurrentUserRole()).thenReturn("DOCTOR");
        assertThatThrownBy(() -> service.accept(List.of(2L), true, "X Y", "Z"))
                .isInstanceOfAny(IllegalArgumentException.class, AccessDeniedException.class);
    }
}
