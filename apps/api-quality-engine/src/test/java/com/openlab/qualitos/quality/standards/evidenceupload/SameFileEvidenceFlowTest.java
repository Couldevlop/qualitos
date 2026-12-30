package com.openlab.qualitos.quality.standards.evidenceupload;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentBlob;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.standards.AdoptionConflictException;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportService;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout;
import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le même fichier, sous deux documents de la GED, ne se lie qu'une fois à une exigence : lu en base. */
@SpringBootTest
@ActiveProfiles("test")
class SameFileEvidenceFlowTest {

    static final UUID USER = UUID.randomUUID();

    @Autowired NormImportService imports;
    @Autowired NormImportPorts.Workbook workbook;
    @Autowired StandardsService standards;
    @Autowired PlatformTransactionManager transactions;
    @Autowired EntityManager em;
    @MockitoBean AiGatewayClient ai;

    UUID tenant;
    UUID adoption;
    List<UUID> requirements;

    @BeforeEach
    void aNormWithTwoRequirements() throws Exception {
        tenant = UUID.randomUUID();
        TenantContext.setTenantId(tenant.toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "none").subject(USER.toString()).build(), List.of()));
        byte[] file = norm();
        NormImportService.Imported imported = new TransactionTemplate(transactions)
                .execute(s -> imports.importNorm(file, true, false));
        adoption = imported.adoptionId();
        requirements = standards.getStandard(imported.standardId()).sections().stream()
                .flatMap(s -> s.clauses().stream()).flatMap(c -> c.requirements().stream())
                .map(StandardsDto.RequirementDetail::id).toList();
    }

    @AfterEach
    void signOut() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    byte[] norm() throws Exception {
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(workbook.template()));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String[] identity = {"DOUBLON-1", "Règles d'atelier", "2026", ""};
            for (int i = 0; i < identity.length; i++) {
                book.getSheet(WorkbookLayout.IDENTITY_SHEET).getRow(i).getCell(1).setCellValue(identity[i]);
            }
            String[][] lines = {
                    {"4", "Atelier", "4.1", "Accueil", "4.1.1", "Présenter les consignes", "Obligatoire", "", ""},
                    {"4", "", "4.1", "", "4.1.2", "Rappeler les consignes", "Recommandé", "", ""}};
            for (int l = 0; l < lines.length; l++) {
                Row row = book.getSheet(WorkbookLayout.REQUIREMENTS_SHEET).createRow(l + 1);
                for (int c = 0; c < lines[l].length; c++) {
                    row.createCell(c).setCellValue(lines[l][c]);
                }
            }
            book.write(out);
            return out.toByteArray();
        }
    }

    <T> T persisted(T entity) {
        return new TransactionTemplate(transactions).execute(s -> {
            em.persist(entity);
            return entity;
        });
    }

    DocumentBlob blob() {
        DocumentBlob blob = new DocumentBlob();
        blob.setTenantId(tenant);
        blob.setSha256((UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", ""));
        blob.setObjectKey("tenants/" + UUID.randomUUID());
        blob.setContentType("application/pdf");
        blob.setOriginalSize(1);
        blob.setStoredSize(1);
        return persisted(blob);
    }

    /** Un document dont chaque version porte le fichier donné, dans l'ordre. */
    UUID document(DocumentBlob... files) {
        Document document = new Document();
        document.setTenantId(tenant);
        document.setCode("PRV-" + UUID.randomUUID());
        document.setTitle("Dossier");
        document.setType(DocumentType.RECORD);
        document.setStatus(DocumentStatus.ACTIVE);
        document.setOwnerId(USER);
        persisted(document);
        for (int i = 0; i < files.length; i++) {
            DocumentVersion version = new DocumentVersion();
            version.setDocument(document);
            version.setVersionNumber(i + 1);
            version.setBlob(files[i]);
            version.setStatus(VersionStatus.DRAFT);
            version.setAuthorId(USER);
            persisted(version);
        }
        return document.getId();
    }

    void link(UUID requirement, UUID document) {
        standards.linkEvidence(adoption, new StandardsDto.LinkEvidenceRequest(
                requirement, EvidenceType.DOCUMENT, document, null, null, USER));
    }

    @Test
    void le_meme_fichier_se_lie_une_seule_fois_a_une_exigence_mais_peut_en_prouver_une_autre() {
        DocumentBlob file = blob();
        UUID first = document(file);
        UUID copy = document(file);
        link(requirements.getFirst(), first);

        assertThat(standards.isSameFileLinked(adoption, requirements.getFirst(), copy)).isTrue();
        assertThatThrownBy(() -> link(requirements.getFirst(), copy))
                .isInstanceOf(AdoptionConflictException.class).hasMessageContaining("file");
        assertThat(standards.listEvidence(adoption)).hasSize(1);

        link(requirements.getLast(), copy);
        assertThat(standards.listEvidence(adoption)).hasSize(2);
    }

    @Test
    void un_autre_fichier_un_document_sans_fichier_et_une_version_depassee_ne_sont_pas_des_doublons() {
        DocumentBlob old = blob();
        link(requirements.getFirst(), document(old, blob()));

        link(requirements.getFirst(), document(blob()));
        link(requirements.getFirst(), document((DocumentBlob) null));
        link(requirements.getFirst(), document(old));

        assertThat(standards.listEvidence(adoption)).hasSize(4);
        assertThat(standards.isSameFileLinked(adoption, requirements.getFirst(), null)).isFalse();
    }
}
