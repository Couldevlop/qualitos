package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentBlob;
import com.openlab.qualitos.quality.docs.DocumentRepository;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.DocumentVersionRepository;
import com.openlab.qualitos.quality.docs.DocumentVersionSignatory;
import com.openlab.qualitos.quality.docs.SignatoryDecision;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.nonconformity.storage.InMemoryObjectStorage;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.DocumentContentReader.DocumentContent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GedDocumentContentReaderTest {

    static final UUID TENANT = UUID.randomUUID();

    DocumentRepository documents;
    DocumentVersionRepository versions;
    InMemoryObjectStorage storage;
    ObjectProvider<ObjectStorage> provider;
    GedDocumentContentReader reader;
    Document document;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        documents = mock(DocumentRepository.class);
        versions = mock(DocumentVersionRepository.class);
        storage = new InMemoryObjectStorage();
        provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(storage);
        reader = new GedDocumentContentReader(documents, versions, provider, () -> TENANT);
        document = new Document();
        document.setId(UUID.randomUUID());
        document.setTenantId(TENANT);
        document.setTitle("Politique qualité v3.2");
        when(documents.findByIdAndTenantId(document.getId(), TENANT)).thenReturn(Optional.of(document));
        when(versions.findByIdAndDocumentId(any(), any())).thenReturn(Optional.empty());
    }

    DocumentVersion version(int number, VersionStatus status, String content) {
        DocumentVersion v = new DocumentVersion();
        v.setId(UUID.randomUUID());
        v.setDocument(document);
        v.setVersionNumber(number);
        v.setStatus(status);
        v.setContent(content);
        v.setContentHash("h" + number);
        document.getVersions().add(v);
        return v;
    }

    DocumentBlob blob(String key, String type, String encoding) {
        DocumentBlob b = new DocumentBlob();
        b.setObjectKey(key);
        b.setContentType(type);
        b.setContentEncoding(encoding);
        return b;
    }

    @Test
    void la_version_en_vigueur_fait_foi_avec_son_statut_et_sa_signature() {
        version(1, VersionStatus.OBSOLETE, "Ancienne politique");
        DocumentVersion current = version(2, VersionStatus.PUBLISHED, "Nous nous engageons à améliorer");
        version(3, VersionStatus.DRAFT, "Brouillon en cours");
        DocumentVersionSignatory signatory = new DocumentVersionSignatory();
        signatory.setDecision(SignatoryDecision.APPROVED);
        current.getSignatories().add(signatory);
        document.setCurrentVersionId(current.getId());
        when(versions.findByIdAndDocumentId(current.getId(), document.getId())).thenReturn(Optional.of(current));

        DocumentContent content = reader.read(document.getId()).orElseThrow();

        assertThat(content.pages()).containsExactly("Nous nous engageons à améliorer");
        assertThat(content.paginated()).isFalse();
        assertThat(content.ref().versionNumber()).isEqualTo(2);
        assertThat(content.ref().versionStatus()).isEqualTo("PUBLISHED");
        assertThat(content.ref().signed()).isTrue();
        assertThat(content.ref().contentHash()).isEqualTo("h2");
        assertThat(content.ref().title()).isEqualTo("Politique qualité v3.2");
    }

    @Test
    void sans_version_publiee_la_derniere_version_est_lue() {
        version(1, VersionStatus.APPROVED, "Première");
        version(2, VersionStatus.DRAFT, "Seconde");
        document.setCurrentVersionId(UUID.randomUUID());

        DocumentContent content = reader.read(document.getId()).orElseThrow();

        assertThat(content.ref().versionNumber()).isEqualTo(2);
        assertThat(content.ref().signed()).isFalse();
    }

    @Test
    void une_signature_en_attente_ne_fait_pas_une_version_signee() {
        DocumentVersion v = version(1, VersionStatus.IN_REVIEW, "Texte");
        DocumentVersionSignatory done = new DocumentVersionSignatory();
        done.setDecision(SignatoryDecision.APPROVED);
        DocumentVersionSignatory waiting = new DocumentVersionSignatory();
        waiting.setDecision(SignatoryDecision.PENDING);
        v.getSignatories().addAll(List.of(done, waiting));
        assertThat(GedDocumentContentReader.signed(v)).isFalse();
    }

    @Test
    void le_fichier_de_la_version_est_relu_et_decompresse() throws IOException {
        DocumentVersion v = version(1, VersionStatus.PUBLISHED, null);
        v.setBlob(blob("k1", "text/plain", "gzip"));
        ByteArrayOutputStream gz = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(gz)) {
            out.write("Engagement de prévention des pollutions".getBytes(StandardCharsets.UTF_8));
        }
        storage.put("k1", "text/plain", "gzip", gz.toByteArray());

        assertThat(reader.read(document.getId()).orElseThrow().pages())
                .containsExactly("Engagement de prévention des pollutions");
    }

    @Test
    void un_fichier_qui_depasse_le_plafond_une_fois_decompresse_n_est_pas_lu() throws IOException {
        DocumentVersion v = version(1, VersionStatus.PUBLISHED, null);
        v.setBlob(blob("bomb", "text/plain", "gzip"));
        ByteArrayOutputStream gz = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(gz)) {
            byte[] chunk = new byte[1024 * 1024];
            Arrays.fill(chunk, (byte) 'a');
            for (int i = 0; i < GedDocumentContentReader.MAX_FILE_BYTES / chunk.length; i++) {
                out.write(chunk);
            }
            out.write('a');
        }
        storage.put("bomb", "text/plain", "gzip", gz.toByteArray());

        assertThat(reader.read(document.getId())).isEmpty();
    }

    @Test
    void un_fichier_non_compresse_se_relit_aussi() {
        DocumentVersion v = version(1, VersionStatus.PUBLISHED, null);
        v.setBlob(blob("k2", "text/plain", null));
        storage.put("k2", "text/plain", "Texte du fichier".getBytes(StandardCharsets.UTF_8));
        assertThat(reader.read(document.getId()).orElseThrow().pages()).containsExactly("Texte du fichier");
    }

    @Test
    void rien_a_lire_ne_produit_rien() {
        assertThat(reader.read(UUID.randomUUID())).isEmpty();
        assertThat(reader.read(document.getId())).as("aucune version").isEmpty();

        version(1, VersionStatus.PUBLISHED, "   ");
        assertThat(reader.read(document.getId())).as("texte vide").isEmpty();
    }

    @Test
    void un_fichier_absent_du_stockage_ou_un_stockage_inactif_ne_produit_rien() {
        DocumentVersion v = version(1, VersionStatus.PUBLISHED, "Texte saisi ignoré quand un fichier existe");
        v.setBlob(blob("absent", "text/plain", null));
        assertThat(reader.read(document.getId())).isEmpty();

        when(provider.getIfAvailable()).thenReturn(null);
        assertThat(reader.read(document.getId())).isEmpty();
    }

    @Test
    void un_format_illisible_ne_produit_rien() {
        DocumentVersion v = version(1, VersionStatus.PUBLISHED, null);
        v.setBlob(blob("img", "image/png", null));
        storage.put("img", "image/png", new byte[]{1, 2, 3});
        assertThat(reader.read(document.getId())).isEmpty();
    }

    @Test
    void un_long_texte_saisi_est_borne() {
        version(1, VersionStatus.PUBLISHED, "x".repeat(GedDocumentContentReader.EXTRACTION_CAP_CHARS + 10));
        assertThat(reader.read(document.getId()).orElseThrow().pages().get(0))
                .hasSize(GedDocumentContentReader.EXTRACTION_CAP_CHARS);
    }
}
