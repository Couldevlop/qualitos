package com.openlab.qualitos.quality;

import com.openlab.qualitos.quality.ai.guard.TokenBucketAiGuard;
import com.openlab.qualitos.quality.config.ModuleEnabledInterceptor;
import com.openlab.qualitos.quality.erpconnector.DynamicsClient;
import com.openlab.qualitos.quality.erpconnector.OracleFusionClient;
import com.openlab.qualitos.quality.erpconnector.SapOdataClient;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boot RÉEL du contexte Spring complet (component scan entier, aucun slice).
 *
 * <p>Classe de bug visée (déjà mordue 2 fois : TokenBucketAiGuard puis clients ERP) :
 * un {@code @Component} avec DEUX constructeurs (prod {@code @Value} + package-private
 * de test) SANS {@code @Autowired} sur celui de prod fait échouer le boot Spring
 * (« No default constructor found »). Les slices Mockito — pattern exclusif du module —
 * ne bootent jamais le contexte, donc la CI ne l'attrapait pas. Ce test comble
 * ce trou : un simple {@code mvn test} révèle désormais tout bug de câblage.
 *
 * <p>Idiome repris d'api-iot-hub ({@code DeviceControllerIntegrationTest}) : H2
 * in-memory MODE=PostgreSQL via {@code application-test.yml}, Flyway désactivé
 * (schéma généré par Hibernate create-drop — le schéma de prod reste validé par
 * les 86 migrations Flyway en environnement réel), JWT resource server pointé sur
 * un issuer factice (décodeur paresseux, jamais résolu au boot). Les beans gardés
 * par {@code @Profile} (fabric, tls…) ne se chargent pas : c'est voulu, ce test
 * cible les beans par défaut.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("web")
class QualityEngineContextLoadsTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertThat(context).isNotNull();
    }

    /**
     * La frontière commerciale des modules doit être ARMÉE dans le contexte réel.
     *
     * <p>Le service dont dépend la garde est déclaré optionnel — il le faut, sinon
     * les quatre-vingt-cinq tranches {@code @WebMvcTest} ne démarreraient plus.
     * Mais cette tolérance a un revers : si le service venait à disparaître du
     * contexte complet, la garde s'abstiendrait EN SILENCE et n'importe quel
     * tenant pourrait écrire dans un module qu'il n'a pas souscrit, sans qu'aucun
     * test ne bronche.
     *
     * <p>Ce banc est le seul endroit où l'absence se verrait, parce qu'il est le
     * seul à monter le contexte entier.
     */
    @Test
    void laGardeDesModulesEstArmeeDansLeContexteReel() {
        assertThat(context.getBean(ModuleEnabledInterceptor.class).isActive())
                .describedAs("garde des modules inactive : la frontiere commerciale ne s'applique plus")
                .isTrue();
    }

    /**
     * Témoin explicite : les beans historiquement cassés par le bug des
     * constructeurs multiples doivent s'instancier au boot par défaut.
     */
    @Test
    void beansHistoriquementFragilesSontInstancies() {
        assertThat(context.getBean(TokenBucketAiGuard.class)).isNotNull();
        assertThat(context.getBean(DynamicsClient.class)).isNotNull();
        assertThat(context.getBean(SapOdataClient.class)).isNotNull();
        assertThat(context.getBean(OracleFusionClient.class)).isNotNull();
    }

    /**
     * Aucun indicateur de santé « mail » quand la brique courriel est éteinte.
     *
     * <p>Régression réelle, arrêtée par le job DAST avant la préproduction :
     * {@code spring.mail.host: ${MAIL_HOST:}} DÉFINIT la propriété — vide, mais
     * définie — et {@code MailSenderAutoConfiguration} ne teste que sa présence.
     * Un {@code JavaMailSender} sans serveur était donc créé, Boot lui adjoignait
     * son indicateur de santé, et {@code /actuator/health} passait à DOWN sur une
     * brique volontairement éteinte. En cluster, la sonde de disponibilité n'aurait
     * jamais été satisfaite : le pod n'aurait reçu aucun trafic, sans que rien dans
     * l'application ne soit en panne.
     *
     * <p>Le test porte sur l'indicateur, pas sur le {@code JavaMailSender} : ce
     * dernier subsiste sans conséquence tant que personne ne l'utilise, et exiger
     * son absence figerait un détail d'auto-configuration au lieu de l'effet visé.
     */
    @Test
    void santeDuCourrielEteinteQuandLaBriqueEstEteinte() {
        assertThat(context.getBeanNamesForType(
                org.springframework.boot.mail.health.MailHealthIndicator.class)).isEmpty();
    }

    /**
     * La session déléguée (ADR 0158) : la porte la lit par un fournisseur
     * optionnel, pour les tranches web. Absente du contexte réel, toute requête
     * déléguée répondrait 503 — fermé, mais hors service.
     */
    @Test
    void laSessionDelegueeEstCableeDansLeContexteReel() {
        assertThat(context.getBeansOfType(
                com.openlab.qualitos.quality.delegation.application.DelegatedRequestService.class)).hasSize(1);
    }
}
