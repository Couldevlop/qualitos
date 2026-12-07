package com.openlab.qualitos.quality.capa.recurrencemeasure.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * CE QUE LES RÉCIDIVES ÉTABLISSENT, et ce qu'on a donc le droit de répondre.
 *
 * <p>La règle de la spécification, en deux phrases : si une récidive est née
 * AVANT la clôture, seul « oui » est recevable ; si une récidive est née APRÈS,
 * seul « non » l'est, et l'efficacité devient « inefficace » qu'elle ait déjà
 * été prononcée ou non.
 *
 * <p>ELLE EST ICI ET NON À L'ÉCRAN. Des cases grisées n'empêchent rien : l'API
 * reste ouverte, et un appel direct — un ERP, un script, la même page rejouée —
 * poserait le verdict que l'écran interdisait. La règle est un invariant du
 * domaine (§18.3 #1), et l'écran n'en est que le reflet.
 *
 * <p>LES DEUX À LA FOIS : « après » l'emporte. Un problème revenu sur une
 * production que la CAPA couvrait établit qu'elle n'a pas tenu, et le fait
 * qu'il soit AUSSI revenu sur du stock antérieur n'y change rien. L'inverse
 * laisserait disqualifier une récidive véritable en produisant une récidive
 * ancienne.
 */
public final class RecurrenceEvidence {

    private static final RecurrenceEvidence AUCUNE = new RecurrenceEvidence(false, false);

    private final boolean beforeClosure;
    private final boolean afterClosure;

    private RecurrenceEvidence(boolean beforeClosure, boolean afterClosure) {
        this.beforeClosure = beforeClosure;
        this.afterClosure = afterClosure;
    }

    /** Aucune récidive reconnue : les deux réponses restent ouvertes. */
    public static RecurrenceEvidence none() {
        return AUCUNE;
    }

    /**
     * Situe chaque récidive par rapport à la clôture.
     *
     * @param closedAt            la clôture de la CAPA ; {@code null} quand le
     *                            dossier n'est pas clos — rien ne se situe
     *                            alors, et aucune réponse n'est imposée.
     * @param manufacturingDays   le jour de fabrication du produit de chaque
     *                            écart récidivant ; une date absente ne compte
     *                            pas. Une récidive sans date de fabrication ne
     *                            se situe pas, et deviner la placerait d'un
     *                            côté ou de l'autre au hasard — donc trancherait
     *                            un verdict sur une invention.
     */
    public static RecurrenceEvidence of(Instant closedAt,
                                        Collection<LocalDate> manufacturingDays) {
        if (closedAt == null || manufacturingDays == null || manufacturingDays.isEmpty()) {
            return AUCUNE;
        }
        LocalDate clotureLe = closedAt.atZone(ZoneOffset.UTC).toLocalDate();
        boolean avant = false;
        boolean apres = false;
        for (LocalDate jour : manufacturingDays) {
            if (jour == null) {
                continue;
            }
            // LE JOUR DE LA CLOTURE COMPTE COMME « AVANT » : une piece sortie le
            // jour meme n'a pas pu beneficier d'une disposition prise ce jour-la.
            // L'inverse aurait fait porter a la CAPA une production qu'elle n'a
            // pas eu le temps de couvrir.
            if (jour.isAfter(clotureLe)) {
                apres = true;
            } else {
                avant = true;
            }
        }
        return new RecurrenceEvidence(avant, apres);
    }

    public boolean hasRecurrenceBeforeClosure() {
        return beforeClosure;
    }

    public boolean hasRecurrenceAfterClosure() {
        return afterClosure;
    }

    /** Les situations relevées, pour l'écran. */
    public List<RecurrenceTiming> timings() {
        if (afterClosure && beforeClosure) {
            return List.of(RecurrenceTiming.BEFORE_CLOSURE, RecurrenceTiming.AFTER_CLOSURE);
        }
        if (afterClosure) {
            return List.of(RecurrenceTiming.AFTER_CLOSURE);
        }
        if (beforeClosure) {
            return List.of(RecurrenceTiming.BEFORE_CLOSURE);
        }
        return List.of();
    }

    /**
     * La seule réponse recevable, s'il n'en reste qu'une.
     *
     * @return {@code Optional.of(false)} si une récidive est née après la
     *         clôture, {@code Optional.of(true)} si toutes sont nées avant,
     *         et {@code Optional.empty()} quand rien n'est établi.
     */
    public Optional<Boolean> imposedAnswer() {
        if (afterClosure) {
            return Optional.of(false);
        }
        if (beforeClosure) {
            return Optional.of(true);
        }
        return Optional.empty();
    }

    /** Vrai quand cette réponse est recevable au vu des récidives. */
    public boolean allows(boolean effective) {
        return imposedAnswer().map(impose -> impose == effective).orElse(true);
    }

    /**
     * La raison du refus, en clair. Elle est destinée à être lue : un auditeur
     * doit comprendre pourquoi le verdict a été repoussé, et l'appelant savoir
     * quoi corriger.
     */
    public String refusal(boolean effective) {
        if (afterClosure && effective) {
            return "Une recidive est nee APRES la cloture de la CAPA : "
                    + "l'efficacite ne peut pas etre confirmee.";
        }
        if (beforeClosure && !effective) {
            return "Les recidives relevees sont nees AVANT la cloture de la CAPA : "
                    + "elles ne la mettent pas en cause, l'inefficacite ne peut pas etre "
                    + "prononcee sur ce fondement.";
        }
        return "Reponse recevable";
    }
}
