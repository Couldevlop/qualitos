package com.openlab.qualitos.quality.procedure.application;

import java.util.List;

/**
 * Le filtrage anti-injection d'une source AVANT qu'elle n'entre dans l'invite
 * (OWASP LLM01). La passerelle refuse une invite entière dès qu'une partie paraît
 * injectée : un seul extrait web ou passage GED piégé ferait échouer la génération
 * de tout client dont les critères le ramènent. Chaque source est donc filtrée seule,
 * avec le filtre même de la passerelle, et seule la source suspecte est écartée.
 */
public interface SourceScreeningPort {

    /**
     * @param fragments les blocs de source tels qu'ils entreront dans l'invite
     * @return un verdict par fragment, dans le même ordre : {@code true} = suspect
     * @throws RuntimeException si le filtrage est indisponible
     */
    List<Boolean> suspicious(List<String> fragments);
}
