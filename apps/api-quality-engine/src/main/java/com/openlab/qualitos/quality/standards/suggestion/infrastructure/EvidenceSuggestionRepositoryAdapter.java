package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestionRepository;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptateur JPA du port {@link EvidenceSuggestionRepository}. Chaque lecture
 * porte le client ; une écriture d'une ligne d'un autre client est refusée.
 */
@Component
public class EvidenceSuggestionRepositoryAdapter implements EvidenceSuggestionRepository {

    /** L'écran lit le registre entier ; au-delà, les plus anciennes ne sont plus affichées. */
    static final int MAX_ROWS = 1000;

    private final EvidenceSuggestionJpaRepository jpa;
    private final ObjectMapper json;

    public EvidenceSuggestionRepositoryAdapter(EvidenceSuggestionJpaRepository jpa, ObjectMapper json) {
        this.jpa = jpa;
        this.json = json;
    }

    @Override
    public EvidenceSuggestion save(EvidenceSuggestion suggestion) {
        EvidenceSuggestionJpaEntity existing = jpa.findById(suggestion.getId()).orElse(null);
        if (existing != null && !existing.getTenantId().equals(suggestion.getTenantId())) {
            throw new IllegalStateException("Écriture refusée : la suggestion appartient à un autre client");
        }
        EvidenceSuggestionJpaEntity saved;
        try {
            // Écrite aussitôt : un conflit de version se voit ici, avant que le
            // journal d'audit ne consigne une décision qu'une autre a devancée.
            saved = jpa.saveAndFlush(EvidenceSuggestionMapper.toEntity(suggestion, existing, json));
        } catch (OptimisticLockingFailureException concurrent) {
            throw new SuggestionStateException(
                    "Cette suggestion a fait l'objet d'une décision entre-temps : rechargez-la");
        }
        return EvidenceSuggestionMapper.toDomain(saved, json);
    }

    @Override
    public Optional<EvidenceSuggestion> findById(UUID tenantId, UUID id) {
        return jpa.findByIdAndTenantId(id, tenantId).map(e -> EvidenceSuggestionMapper.toDomain(e, json));
    }

    @Override
    public List<EvidenceSuggestion> findByTenant(UUID tenantId) {
        return jpa.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, MAX_ROWS)).stream()
                .map(e -> EvidenceSuggestionMapper.toDomain(e, json)).toList();
    }

    @Override
    public boolean existsFor(UUID tenantId, UUID sourceEvidenceId, ClauseKey target) {
        return jpa.existsByTenantIdAndSourceEvidenceIdAndTargetStandardCodeAndTargetClauseCode(
                tenantId, sourceEvidenceId, target.standardCode(), target.clauseCode());
    }
}
