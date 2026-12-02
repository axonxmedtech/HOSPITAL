package com.hms.service.legal;

import com.hms.entity.LegalDocument;
import com.hms.repository.HospitalRepository;
import com.hms.repository.LegalAcceptanceRepository;
import com.hms.repository.LegalDocumentRepository;
import com.hms.security.SecurityContextHelper;
import com.hms.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LegalDocumentServiceTest {

    @Mock LegalDocumentRepository documents;
    @Mock LegalAcceptanceRepository acceptances;
    @Mock HospitalRepository hospitals;
    @Mock SecurityContextHelper securityHelper;
    @Mock AuditLogService auditLogService;

    LegalDocumentService service;

    @BeforeEach
    void setUp() {
        service = new LegalDocumentService(documents, acceptances, hospitals, securityHelper, auditLogService);
        when(documents.save(any())).thenAnswer(i -> i.getArgument(0));
        when(securityHelper.getCurrentUserEmail()).thenReturn("sa@platform.test");
    }

    @Test
    void createDraft_numbersVersionsPerType() {
        when(documents.maxVersion("PRIVACY_POLICY")).thenReturn(2);
        LegalDocument d = service.createDraft("privacy-policy", null, "We protect data.", "first");
        assertThat(d.getVersion()).isEqualTo(3);
        assertThat(d.getStatus()).isEqualTo(LegalDocument.DRAFT);
        assertThat(d.getTitle()).isEqualTo("Privacy Policy");
        assertThat(d.getContentHash()).isNull();
    }

    @Test
    void createDraft_rejectsUnknownTypeAndEmptyText() {
        assertThatThrownBy(() -> service.createDraft("NDA", "x", "y", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.createDraft("STAFF_TERMS", "x", "  ", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void publish_freezesTextWithHash_andRetiresThePreviousVersion() {
        LegalDocument old = new LegalDocument();
        old.setDocType("TERMS_OF_SERVICE");
        old.setStatus(LegalDocument.PUBLISHED);
        LegalDocument draft = new LegalDocument();
        draft.setId(5L);
        draft.setDocType("TERMS_OF_SERVICE");
        draft.setVersion(2);
        draft.setContent("v2 text");
        draft.setStatus(LegalDocument.DRAFT);
        when(documents.findByIdAndStatus(5L, LegalDocument.DRAFT)).thenReturn(Optional.of(draft));
        when(documents.findFirstByDocTypeAndStatus("TERMS_OF_SERVICE", LegalDocument.PUBLISHED)).thenReturn(Optional.of(old));
        long genBefore = service.generation();

        LegalDocument out = service.publish(5L);

        assertThat(out.getStatus()).isEqualTo(LegalDocument.PUBLISHED);
        assertThat(out.getContentHash()).isEqualTo(LegalDocumentService.sha256("v2 text")).hasSize(64);
        assertThat(out.getPublishedAt()).isNotNull();
        assertThat(old.getStatus()).isEqualTo(LegalDocument.RETIRED);
        assertThat(service.generation()).isGreaterThan(genBefore);
        verify(auditLogService).logAction(org.mockito.ArgumentMatchers.eq("LEGAL_DOCUMENT_PUBLISHED"), any(), any(), any(), any(), any(), any());
    }

    @Test
    void aPublishedDocumentCannotBeEdited() {
        when(documents.findByIdAndStatus(9L, LegalDocument.DRAFT)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateDraft(9L, "t", "changed", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("frozen");
        assertThatThrownBy(() -> service.publish(9L)).isInstanceOf(IllegalArgumentException.class);
    }
}
