package com.openlab.qualitos.quality.airouting.infrastructure;

import com.openlab.qualitos.quality.airouting.application.AiKeyCipher;
import com.openlab.qualitos.quality.airouting.application.AiKeyVaultUnavailableException;
import com.openlab.qualitos.quality.airouting.domain.AiKeyScope;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.AiProviderKey;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Chiffrement réel, adaptateur JPA et journal des clés de fournisseur (ADR 0169). */
class AiProviderKeyInfrastructureTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ADMIN = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");
    private static final String MASTER = "m".repeat(40);
    private static final String SECRET = "s".repeat(20) + "WXYZ";

    // ---- chiffrement -------------------------------------------------------------

    @Test
    void le_chiffre_est_authentifie_non_deterministe_et_ne_contient_pas_la_cle() {
        SecretCipherAiKeyCipher cipher = new SecretCipherAiKeyCipher(MASTER);

        String a = cipher.encrypt(SECRET);
        String b = cipher.encrypt(SECRET);

        assertThat(cipher.available()).isTrue();
        assertThat(a).isNotEqualTo(b).doesNotContain(SECRET);
        assertThat(new String(Base64.getDecoder().decode(a))).doesNotContain(SECRET);
        assertThat(cipher.decrypt(a)).isEqualTo(SECRET);
        assertThat(cipher.decrypt(b)).isEqualTo(SECRET);
    }

    @Test
    void un_chiffre_altere_ou_venu_d_une_autre_cle_maitre_ne_se_relit_pas() {
        SecretCipherAiKeyCipher cipher = new SecretCipherAiKeyCipher(MASTER);
        String sealed = cipher.encrypt(SECRET);
        byte[] raw = Base64.getDecoder().decode(sealed);
        raw[raw.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(raw);

        assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecretCipherAiKeyCipher("o".repeat(40)).decrypt(sealed))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sans_cle_maitre_ou_avec_une_cle_trop_courte_le_coffre_refuse_d_ecrire_comme_de_relire() {
        for (String master : new String[] {null, "", "   ", "c".repeat(31)}) {
            AiKeyCipher closed = new SecretCipherAiKeyCipher(master);
            assertThat(closed.available()).isFalse();
            assertThatThrownBy(() -> closed.encrypt(SECRET)).isInstanceOf(AiKeyVaultUnavailableException.class);
            assertThatThrownBy(() -> closed.decrypt("x")).isInstanceOf(AiKeyVaultUnavailableException.class);
        }
        assertThat(new AiKeyVaultUnavailableException().getMessage()).contains("QUALITOS_AI_KEYS_SECRET_KEY");
    }

    @Test
    void le_cablage_rend_un_coffre_ouvert_ou_ferme_selon_la_cle_maitre() {
        AiRoutingBeanConfiguration config = new AiRoutingBeanConfiguration();
        assertThat(config.aiKeyCipher(MASTER).available()).isTrue();
        assertThat(config.aiKeyCipher("").available()).isFalse();
    }

    // ---- adaptateur JPA ----------------------------------------------------------

    private static AiProviderKeyJpaEntity row(String scope, UUID tenant, String provider) {
        AiProviderKeyJpaEntity e = new AiProviderKeyJpaEntity();
        e.setId(UUID.randomUUID());
        e.setScope(scope);
        e.setTenantId(tenant);
        e.setProvider(provider);
        e.setKeyCipher("CHIFFRE");
        e.setKeyLast4("WXYZ");
        e.setUpdatedAt(NOW);
        e.setUpdatedBy(ADMIN);
        return e;
    }

    @Test
    void l_adaptateur_lit_chaque_portee_par_sa_propre_requete() {
        AiProviderKeyJpaRepository jpa = mock(AiProviderKeyJpaRepository.class);
        when(jpa.findPlatform("mistral")).thenReturn(Optional.of(row("PLATFORM", null, "mistral")));
        when(jpa.findForTenant(TENANT, "anthropic")).thenReturn(Optional.of(row("TENANT", TENANT, "anthropic")));
        when(jpa.listPlatform()).thenReturn(List.of(row("PLATFORM", null, "mistral")));
        when(jpa.listForTenant(TENANT)).thenReturn(List.of(row("TENANT", TENANT, "anthropic")));
        AiProviderKeyRepositoryAdapter adapter = new AiProviderKeyRepositoryAdapter(jpa);

        AiProviderKey platform = adapter.findPlatform(AiProvider.MISTRAL).orElseThrow();
        assertThat(platform.getScope()).isEqualTo(AiKeyScope.PLATFORM);
        assertThat(platform.getTenantId()).isEmpty();
        AiProviderKey own = adapter.findForTenant(TENANT, AiProvider.ANTHROPIC).orElseThrow();
        assertThat(own.getTenantId()).contains(TENANT);
        assertThat(own.getCipherText()).isEqualTo("CHIFFRE");
        assertThat(adapter.listPlatform()).hasSize(1);
        assertThat(adapter.listForTenant(TENANT)).extracting(AiProviderKey::getProvider)
                .containsExactly(AiProvider.ANTHROPIC);

        adapter.deletePlatform(AiProvider.MISTRAL);
        adapter.deleteForTenant(TENANT, AiProvider.ANTHROPIC);
        verify(jpa).deletePlatform("mistral");
        verify(jpa).deleteForTenant(TENANT, "anthropic");
    }

    @Test
    void enregistrer_remplace_la_ligne_existante_ou_en_cree_une() {
        AiProviderKeyJpaRepository jpa = mock(AiProviderKeyJpaRepository.class);
        AiProviderKeyJpaEntity existing = row("TENANT", TENANT, "mistral");
        UUID existingId = existing.getId();
        when(jpa.findForTenant(TENANT, "mistral")).thenReturn(Optional.of(existing));
        when(jpa.findPlatform("anthropic")).thenReturn(Optional.empty());
        when(jpa.save(any())).thenAnswer(inv -> inv.getArgument(0));
        AiProviderKeyRepositoryAdapter adapter = new AiProviderKeyRepositoryAdapter(jpa);

        AiProviderKey replaced = adapter.save(AiProviderKey.forTenant(TENANT, AiProvider.MISTRAL, "NOUVEAU", "ABCD",
                NOW.plusSeconds(60), ADMIN));
        AiProviderKey created = adapter.save(AiProviderKey.platform(AiProvider.ANTHROPIC, "CHIFFRE-DE-PLATEFORME", "EFGH", NOW, ADMIN));

        ArgumentCaptor<AiProviderKeyJpaEntity> saved = ArgumentCaptor.forClass(AiProviderKeyJpaEntity.class);
        verify(jpa, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(0).getId()).isEqualTo(existingId);
        assertThat(saved.getAllValues().get(0).getKeyCipher()).isEqualTo("NOUVEAU");
        assertThat(replaced.getLastFour()).isEqualTo("ABCD");
        AiProviderKeyJpaEntity fresh = saved.getAllValues().get(1);
        assertThat(fresh.getId()).isNotNull();
        assertThat(fresh.getScope()).isEqualTo("PLATFORM");
        assertThat(fresh.getTenantId()).isNull();
        assertThat(fresh.getProvider()).isEqualTo("anthropic");
        assertThat(created.getScope()).isEqualTo(AiKeyScope.PLATFORM);
        assertThat(fresh.toString()).doesNotContain("CHIFFRE-DE-PLATEFORME").contains("****EFGH");
    }

    // ---- journal ------------------------------------------------------------------

    @Test
    void le_journal_porte_la_portee_le_fournisseur_et_quatre_caracteres_jamais_la_cle() {
        AuditEventService events = mock(AuditEventService.class);
        AuditLogAiProviderKeyPublisher publisher = new AuditLogAiProviderKeyPublisher(events);

        publisher.stored(TENANT, AiKeyScope.TENANT, TENANT, AiProvider.MISTRAL, "WXYZ", false, ADMIN);
        publisher.stored(TENANT, AiKeyScope.PLATFORM, null, AiProvider.ANTHROPIC, "a\"\\b", true, ADMIN);
        publisher.removed(TENANT, AiKeyScope.TENANT, TENANT, AiProvider.MISTRAL, "WXYZ", ADMIN);

        ArgumentCaptor<AuditEventDto.RecordEventRequest> req = ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(events, org.mockito.Mockito.times(3)).recordForTenant(eq(TENANT), req.capture());
        List<AuditEventDto.RecordEventRequest> all = req.getAllValues();
        assertThat(all).extracting(AuditEventDto.RecordEventRequest::action).containsExactly(
                AuditLogAiProviderKeyPublisher.STORED, AuditLogAiProviderKeyPublisher.REPLACED,
                AuditLogAiProviderKeyPublisher.REMOVED);
        assertThat(all).allMatch(r -> AuditLogAiProviderKeyPublisher.RESOURCE.equals(r.resourceType()));
        assertThat(all.get(0).payloadJson())
                .isEqualTo("{\"scope\":\"TENANT\",\"provider\":\"mistral\",\"lastFour\":\"WXYZ\"}");
        assertThat(all.get(0).summary()).isEqualTo("Clé du client mistral : enregistrée");
        assertThat(all.get(1).resourceId()).isNull();
        assertThat(all.get(1).summary()).isEqualTo("Clé de plateforme anthropic : remplacée");
        assertThat(all.get(1).payloadJson()).contains("\"lastFour\":\"a\\\"\\\\b\"");
        assertThat(all.get(2).summary()).endsWith("retirée");
    }
}
