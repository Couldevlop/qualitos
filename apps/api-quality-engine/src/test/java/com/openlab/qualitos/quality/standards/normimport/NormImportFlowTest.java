package com.openlab.qualitos.quality.standards.normimport;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.standards.StandardNotFoundException;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.normimport.application.InvalidNormException;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportService;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue;
import com.openlab.qualitos.quality.standards.normimport.domain.WorkbookLayout;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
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
import static org.mockito.Mockito.verifyNoInteractions;

/** Du classeur à l'adoption, à travers les vraies couches : seule la passerelle IA est simulée. */
@SpringBootTest
@ActiveProfiles("test")
class NormImportFlowTest {

    @Autowired NormImportService service;
    @Autowired NormImportPorts.Workbook workbook;
    @Autowired StandardsService standards;
    @Autowired RequirementProposalService proposals;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean AiGatewayClient ai;

    @BeforeEach
    void signIn() {
        TenantContext.setTenantId(UUID.randomUUID().toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "none").subject(UUID.randomUUID().toString()).build(), List.of()));
    }

    @AfterEach
    void signOut() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    byte[] file(String code) throws Exception {
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(workbook.template()));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String[] identity = {code, "Règles d'atelier", "2026", ""};
            for (int i = 0; i < identity.length; i++) {
                book.getSheet(WorkbookLayout.IDENTITY_SHEET).getRow(i).getCell(1).setCellValue(identity[i]);
            }
            String[][] lines = {
                    {"4", "Atelier", "4.1", "Accueil", "4.1.1", "Présenter les consignes", "Obligatoire", "Fiche", "Élevé"},
                    {"4", "", "4.1", "", "4.1.2", "Rappeler les consignes", "Recommandé", "", ""},
                    {"5", "Contrôle", "5.1", "Tournée", "5.1.1", "Faire une tournée", "Obligatoire", "", ""}};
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

    NormImportService.Imported importNorm(String code, boolean ai) throws Exception {
        byte[] file = file(code);
        return new TransactionTemplate(transactions).execute(s -> service.importNorm(file, true, ai));
    }

    @Test
    void la_norme_importee_est_adoptee_complete_et_fermee_a_l_IA() throws Exception {
        NormImportService.Imported imported = importNorm("ATELIER-1", false);

        StandardsDto.StandardDetail norm = standards.getStandard(imported.standardId());
        assertThat(norm.owned()).isTrue();
        assertThat(norm.imported()).isTrue();
        assertThat(norm.aiTextAllowed()).isFalse();
        assertThat(norm.sections()).extracting(StandardsDto.SectionDetail::code).containsExactly("4", "5");
        assertThat(norm.sections().getFirst().clauses().getFirst().requirements())
                .extracting(StandardsDto.RequirementDetail::code).containsExactly("4.1.1", "4.1.2");
        assertThat(standards.listAdoptions(null, PageRequest.of(0, 10)).getContent())
                .extracting(StandardsDto.AdoptionResponse::id).containsExactly(imported.adoptionId());
        assertThat(standards.computeAuditBlanc(imported.adoptionId()).mustTotal()).isEqualTo(2);

        assertThat(proposals.forFile(imported.adoptionId(), "a.txt", "text/plain", "Consignes".getBytes()).outcome())
                .isEqualTo(RequirementProposalService.Outcome.AI_NOT_ALLOWED);
        verifyNoInteractions(ai);
    }

    @Test
    void un_autre_client_ne_la_voit_pas_et_peut_porter_le_meme_code() throws Exception {
        UUID standardId = importNorm("ATELIER-2", true).standardId();
        assertThat(standards.getStandard(standardId).aiTextAllowed()).isTrue();

        TenantContext.setTenantId(UUID.randomUUID().toString());
        assertThatThrownBy(() -> standards.getStandard(standardId)).isInstanceOf(StandardNotFoundException.class);
        assertThat(service.preview(file("ATELIER-2")).importable()).isTrue();
        assertThat(importNorm("ATELIER-2", false).standardId()).isNotEqualTo(standardId);
    }

    @Test
    void le_meme_code_ne_s_importe_pas_deux_fois_meme_en_changeant_la_casse() throws Exception {
        importNorm("ATELIER-3", false);

        assertThatThrownBy(() -> importNorm("atelier-3", false)).isInstanceOfSatisfying(InvalidNormException.class,
                e -> assertThat(e.issues()).extracting(ImportIssue::code)
                        .containsExactly(ImportIssue.Code.CODE_ALREADY_USED));
    }
}
