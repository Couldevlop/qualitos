package com.openlab.qualitos.quality.capa.effectiveness.domain;

/**
 * Où en est un dossier CAPA du point de vue de l'évaluation d'efficacité
 * (ADR 0108).
 *
 * <p><b>Jamais saisi, toujours calculé.</b> Un état d'avancement qu'on peut
 * poser à la main finit par mentir : il se fixe le jour où quelqu'un y pense, et
 * reste ensuite en place pendant que les actions, elles, avancent. Ici il se
 * déduit de trois faits vérifiables — le statut du dossier, ses actions
 * réalisées, et le dernier verdict rendu — et il ne peut donc pas être périmé.
 *
 * <p>C'est aussi ce qui permet à l'écran d'annoncer le verrou <em>avant</em> le
 * clic plutôt qu'un refus après : {@link #AWAITING_EVALUATION} est exactement la
 * condition dans laquelle le formulaire s'ouvre, et c'est la même que celle que
 * le service vérifiera.
 */
public enum EvaluationStage {

    /**
     * Des actions restent à mener, ou le dossier n'a pas encore été déclaré
     * résolu. L'évaluation est verrouillée : juger l'effet d'une action qu'on
     * n'a pas menée n'a aucun sens.
     */
    ACTIONS_IN_PROGRESS,

    /**
     * Dossier résolu, toutes ses actions réalisées. C'est le travail en attente,
     * et le seul chiffre de cet écran sur lequel on agit.
     */
    AWAITING_EVALUATION,

    /** Jugé efficace : le critère est atteint, le dossier est clos. */
    CLOSED_EFFECTIVE,

    /**
     * Jugé efficace, mais le dossier n'est pas clos : la clôture reste à poser.
     *
     * <p>Sans cet état, un dossier résolu dont l'efficacité venait d'être jugée
     * repartait en {@link #AWAITING_EVALUATION} : l'écran RÉCLAMAIT une
     * évaluation DÉJÀ FAITE, et le verdict s'affichait à côté, sur la même
     * ligne. On ne peut pas demander un travail et en montrer le résultat dans
     * la même phrase sans apprendre au lecteur à ne plus lire l'écran.
     *
     * <p>Le cas se produit normalement : un verdict porté depuis le 8D juge une
     * ACTION (ADR 0131, 0132) et ne clôt pas le dossier, et une clôture peut
     * être retenue par ailleurs — une non-conformité liée encore ouverte, par
     * exemple.
     *
     * <p>Le formulaire y reste OUVERT : un verdict se révise (ADR 0108), et le
     * fermer ici figerait le jugement au moment précis où il devient relisable.
     */
    EFFECTIVE_AWAITING_CLOSURE,

    /**
     * Clos, mais sa vérification reste due (ADR 0147).
     *
     * <p>La clôture n'attend plus le verdict : elle se mesure un à deux mois
     * après le geste, et retenir le dossier tout ce temps gardait ouvert un
     * travail qui était fini. Le dossier se ferme donc sans juger — et c'est
     * précisément pourquoi cet état existe. Sans lui, il basculerait en
     * {@link #CLOSED_EFFECTIVE}, sortirait du plan de travail, et la
     * vérification due disparaîtrait de l'écran qui sert à la réclamer : on
     * n'aurait pas différé la boucle d'efficacité, on l'aurait oubliée.
     *
     * <p>Le formulaire y est OUVERT, au même titre qu'en
     * {@link #AWAITING_EVALUATION} : c'est le seul moment où le verdict
     * différé peut être porté.
     */
    CLOSED_AWAITING_VERIFICATION,

    /**
     * Jugé partiellement efficace : une action complémentaire est attendue, et
     * le dossier est reparti en traitement.
     *
     * <p>Distinct de {@link #REOPENED}, et pas par souci de nuance : ici la
     * cause était la bonne et l'action ne va pas assez loin ; là, c'est la cause
     * qu'il faut reprendre. Deux travaux différents, confiés à deux moments
     * différents du raisonnement.
     *
     * <p>Cet état n'est pas définitif : dès que l'action complémentaire est
     * réalisée et le dossier de nouveau résolu, il repasse en
     * {@link #AWAITING_EVALUATION}. C'est pourquoi le statut du dossier compte
     * autant que le verdict — sans lui, un dossier qui a repris sa marche
     * resterait affiché comme en attente d'une action déjà faite.
     */
    COMPLEMENTARY_ACTION_EXPECTED,

    /** Jugé inefficace : le dossier est rouvert, l'analyse des causes est à refaire. */
    REOPENED;

    /**
     * L'état d'un dossier, déduit de son statut, de ses actions et de son
     * dernier verdict.
     *
     * <p>L'ordre de lecture n'est pas indifférent. Le statut tranche d'abord :
     * clos, le dossier l'est ; résolu, il attend un jugement. Ce n'est que
     * lorsqu'il est reparti en traitement que le dernier verdict dit
     * <em>pourquoi</em> il y est reparti — et cette raison-là est l'information
     * que l'écran doit montrer, parce qu'elle désigne le travail à faire.
     *
     * @param closed       le dossier est-il clos ?
     * @param resolved     le dossier est-il déclaré résolu (en attente de
     *                     vérification) ?
     * @param lastVerdict  le dernier verdict rendu, ou {@code null} si aucune
     *                     évaluation n'a eu lieu
     * @param actionsTotal nombre d'actions portées par le dossier
     * @param actionsDone  nombre d'actions réalisées
     */
    public static EvaluationStage of(boolean closed, boolean resolved,
                                     EffectivenessVerdict lastVerdict,
                                     int actionsTotal, int actionsDone,
                                     boolean verificationOwed) {
        if (actionsTotal < 0 || actionsDone < 0 || actionsDone > actionsTotal) {
            throw new IllegalArgumentException(
                    "Décompte d'actions incohérent : " + actionsDone + " / " + actionsTotal);
        }
        if (closed && resolved) {
            throw new IllegalArgumentException("Un dossier ne peut être à la fois clos et résolu");
        }
        if (closed) {
            // Clos SANS avoir jugé, alors qu'un verdict était promis : le
            // travail est fini, la vérification ne l'est pas (ADR 0147).
            return verificationOwed ? CLOSED_AWAITING_VERIFICATION : CLOSED_EFFECTIVE;
        }
        if (resolved) {
            // UN VERDICT DEJA RENDU SE LIT. Cette branche sortait sans jamais
            // regarder `lastVerdict` : un dossier resolu dont l'efficacite
            // venait d'etre jugee repartait en AWAITING_EVALUATION, et l'ecran
            // reclamait une evaluation deja faite, verdict affiche a cote.
            //
            // SEUL « EFFICACE » FAIT EXCEPTION, et la raison tient en une
            // phrase : c'est le seul verdict qui NE RENVOIE PERSONNE
            // TRAVAILLER. « Partiellement efficace » attendait une action
            // complementaire, « inefficace » faisait reprendre l'analyse ; que
            // le dossier soit de nouveau RESOLU signifie que ce travail est
            // fait, et qu'un NOUVEAU jugement est du. Les rendre ici
            // figerait l'ancien verdict et refuserait la seule chose a faire.
            // Un dossier SANS action n'est pas « prêt à évaluer » : il n'y a
            // rien dont on puisse vérifier l'efficacité. Et une action ajoutée
            // APRÈS la résolution reverrouille le formulaire — c'est le même
            // raisonnement que ClosureBlockerCode.ACTIONS_NOT_DONE, et la même
            // réponse.
            boolean allDone = actionsTotal > 0 && actionsDone == actionsTotal;
            if (!allDone) {
                // LA GARDE PASSE AVANT LE VERDICT, et l'ordre inverse etait un
                // defaut : un verdict rendu puis une action ajoutee laissait le
                // dossier « juge efficace » alors qu'un travail courait encore,
                // et rouvrait le formulaire que cette garde ferme.
                return ACTIONS_IN_PROGRESS;
            }
            return lastVerdict == EffectivenessVerdict.EFFECTIVE
                    ? EFFECTIVE_AWAITING_CLOSURE
                    : AWAITING_EVALUATION;
        }
        if (lastVerdict == null) {
            return ACTIONS_IN_PROGRESS;
        }
        return switch (lastVerdict) {
            // Un verdict d'efficacité sur un dossier qui n'est plus clos : le
            // dossier a été repris après sa clôture. Le travail en cours primant
            // sur le jugement passé, on le lit comme tel.
            case EFFECTIVE -> ACTIONS_IN_PROGRESS;
            case PARTIAL -> COMPLEMENTARY_ACTION_EXPECTED;
            case INEFFECTIVE -> REOPENED;
        };
    }

    /**
     * Le formulaire d'évaluation est-il ouvert dans cet état ?
     *
     * <p>Le verrou tient sur UN point, et un seul : on ne juge pas l'effet d'un
     * travail qu'on n'a pas mené. Un dossier dont les actions sont en cours
     * reste donc fermé, et un dossier reparti en traitement doit d'abord être
     * résolu de nouveau.
     *
     * <p>EN REVANCHE, UN VERDICT DÉJÀ RENDU NE FERME RIEN. Il se révise
     * (ADR 0108), et c'est tout l'objet de la mesure par récidive : une
     * récidive née après la clôture dément une efficacité déjà prononcée. Un
     * formulaire fermé sur « efficace » aurait interdit d'enregistrer ce
     * démenti depuis l'écran même qui sert à le constater.
     */
    public boolean allowsEvaluation() {
        return this == AWAITING_EVALUATION
                || this == CLOSED_AWAITING_VERIFICATION
                || this == EFFECTIVE_AWAITING_CLOSURE;
    }

    /** Le dossier compte-t-il encore parmi les sujets ouverts ? */
    public boolean stillOpen() {
        // Un dossier clos ne compte plus parmi les sujets ouverts, même s'il
        // doit encore son verdict : son TRAVAIL est fini, et c'est ce que ce
        // décompte mesure. Ce qui reste dû se compte avec les évaluations à
        // faire, pas avec les dossiers en cours.
        return this != CLOSED_EFFECTIVE && this != CLOSED_AWAITING_VERIFICATION;
    }
}
