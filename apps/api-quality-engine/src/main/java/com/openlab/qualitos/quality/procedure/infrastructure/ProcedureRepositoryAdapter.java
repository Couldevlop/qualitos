package com.openlab.qualitos.quality.procedure.infrastructure;

import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureListing;
import com.openlab.qualitos.quality.procedure.domain.ProcedureRepository;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStatus;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Réalise le port de persistance. Le verrou optimiste est vérifié À LA MAIN : la
 * ligne relue est gérée par le contexte de persistance, et sa version serait celle
 * qu'on vient de lire, non celle sur laquelle l'utilisateur a travaillé.
 */
public class ProcedureRepositoryAdapter implements ProcedureRepository {

    static final String CONFLICT = "La procédure a changé entre-temps : rechargez-la avant de reprendre.";

    private final ProcedureJpaRepository jpa;
    private final ProcedureMapper mapper;

    public ProcedureRepositoryAdapter(ProcedureJpaRepository jpa, ProcedureMapper mapper) {
        this.jpa = jpa;
        this.mapper = mapper;
    }

    @Override
    public Procedure save(Procedure procedure) {
        ProcedureJpaEntity e = jpa.findByIdAndTenantId(procedure.id(), procedure.tenantId()).orElse(null);
        if (e == null) {
            e = new ProcedureJpaEntity();
        } else if (!Objects.equals(e.getLockVersion(), procedure.lockVersion())) {
            throw new ProcedureStateException(CONFLICT);
        }
        mapper.copyToEntity(procedure, e);
        try {
            return mapper.toDomain(jpa.saveAndFlush(e));
        } catch (OptimisticLockingFailureException ex) {
            throw new ProcedureStateException(CONFLICT);
        }
    }

    @Override
    public Optional<Procedure> findById(UUID tenantId, UUID id) {
        return jpa.findByIdAndTenantId(id, tenantId).map(mapper::toDomain);
    }

    @Override
    public List<ProcedureListing> findListing(UUID tenantId) {
        return jpa.findListing(tenantId).stream().map(ProcedureRepositoryAdapter::listing).toList();
    }

    @Override
    public List<ProcedureListing> findListingVisibleTo(UUID tenantId, UUID accountId) {
        List<UUID> ids = jpa.findIdsVisibleTo(tenantId, accountId, signatoryProbe(accountId));
        if (ids.isEmpty()) {
            return List.of();
        }
        return jpa.findListingByIds(tenantId, ids).stream().map(ProcedureRepositoryAdapter::listing).toList();
    }

    /** Le motif JSONB d'un signataire : un tableau qui contient une ligne de ce compte. */
    static String signatoryProbe(UUID accountId) {
        return "[{\"accountId\":\"" + Objects.requireNonNull(accountId, "compte") + "\"}]";
    }

    private static ProcedureListing listing(ProcedureJpaRepository.ListingRow r) {
        return new ProcedureListing(r.getId(), r.getCode(), r.getTitre(), r.getVersion(),
                ProcedureStatus.valueOf(r.getStatus()), r.getUpdatedAt());
    }

    @Override
    public int nextSequence(UUID tenantId, String codePrefix) {
        Pattern number = Pattern.compile("^" + Pattern.quote(codePrefix) + "(\\d{1,9})$");
        int max = 0;
        // Le préfixe est « PR- » suivi d'un code de catégorie de la liste fermée (lettres
        // majuscules) : il ne porte aucun joker de LIKE.
        for (String code : jpa.findCodesLike(tenantId, codePrefix + "%")) {
            Matcher m = number.matcher(code);
            if (m.matches()) {
                max = Math.max(max, Integer.parseInt(m.group(1)));
            }
        }
        return max + 1;
    }
}
