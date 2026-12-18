package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Le registre des versions GED versées au corpus RAG. */
public interface ProcedureRagIngestionJpaRepository extends JpaRepository<ProcedureRagIngestionJpaEntity, UUID> {

    /**
     * Inscrit les versions versées dans une transaction À PART : l'alimentation du
     * corpus enrichit la rédaction sans la conditionner. Un échec d'écriture ici (deux
     * rédactions qui versent la même version au même instant) ne doit pas condamner
     * la transaction de la génération qui l'a déclenchée.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    default void recordAll(List<ProcedureRagIngestionJpaEntity> rows) {
        saveAll(rows);
    }
}
