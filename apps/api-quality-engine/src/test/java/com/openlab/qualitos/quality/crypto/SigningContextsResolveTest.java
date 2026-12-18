package com.openlab.qualitos.quality.crypto;

import com.openlab.qualitos.crypto.application.CryptoSuiteConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TOUT CONTEXTE SOUS LEQUEL LE MOTEUR SIGNE DOIT SE RÉSOUDRE.
 *
 * <p>Ce banc existe parce qu'un contexte absent du registre ne tombe pas en
 * repli : {@code HybridSignatureService.sign} lève, donc le geste échoue —
 * toujours, et dans tous les environnements. « eightd-report » manquait, et
 * l'émission de la version finale d'un rapport 8D était impossible depuis le
 * premier jour ; « control-plan » manquait aussi, et l'approbation d'un plan
 * de surveillance aurait échoué de la même façon.
 *
 * <p><b>Pourquoi les bancs des scelleurs ne l'avaient pas vu</b> : ils simulent
 * {@code HybridSignatureService}, qui accepte alors n'importe quelle chaîne. Le
 * défaut vivait exactement dans la couture que le double remplaçait. Celui-ci
 * interroge donc le registre RÉEL.
 *
 * <p>Un nouveau {@code SIGN_CONTEXT} dans le moteur s'ajoute ici ET dans
 * {@link CryptoSuiteConfig} ; la liste se relit par
 * {@code grep -rn "SIGN_CONTEXT\s*=" apps/api-quality-engine/src/main}.
 */
class SigningContextsResolveTest {

    private final CryptoSuiteConfig suites = new CryptoSuiteConfig();

    @ParameterizedTest(name = "le contexte « {0} » se resout")
    @ValueSource(strings = {
            "eightd-report",   // EightDSealAdapter        — rapport 8D émis
            "control-plan",    // ControlPlanSealAdapter   — plan de surveillance approuvé
            "procedure",       // ProcedureContextAdapters.Seal — procédure approuvée
            "certificate",     // AcademyCertificateService
            "blockchain-block",// SignedAnchorAdapter
            "dashboard",       // DashboardLayoutService
            "audit-report"     // DashboardExportService, CertificationBlancService,
                               // CertificationDossierService, SignedAnchorDossierIntegrityAdapter
    })
    void chaqueContexteDeSignatureSeResout(String contexte) {
        assertThat(suites.resolveFor(contexte))
                .withFailMessage("Aucune suite pour « %s » : toute signature sous ce contexte"
                        + " leve, donc le geste echoue dans tous les environnements."
                        + " Ajoutez-le aux contextes applicables d'une suite.", contexte)
                .isPresent();
    }

    @Test
    @DisplayName("les deux documents opposables sont signes en HYBRIDE (§11.4)")
    void lesDocumentsOpposablesSontHybrides() {
        // Un 8D remis a un client automobile, un plan de surveillance approuve :
        // tous deux restent opposables des annees. Le jour ou la courbe
        // classique cedera, le post-quantique tiendra encore.
        for (String contexte : new String[] {"eightd-report", "control-plan", "procedure"}) {
            assertThat(suites.resolveFor(contexte).orElseThrow().hybridSignature())
                    .withFailMessage("« %s » doit etre signe en hybride", contexte)
                    .isNotNull();
        }
    }

    @Test
    @DisplayName("un contexte inconnu ne se resout pas : le registre ne devine rien")
    void unContexteInconnuNeSeResoutPas() {
        // La garde de ce banc : sans elle, un registre qui rendrait n'importe
        // quelle suite par defaut le ferait passer au vert sans rien prouver.
        assertThat(suites.resolveFor("contexte-qui-n-existe-pas")).isEmpty();
        assertThat(suites.resolveFor(null)).isEmpty();
    }
}
