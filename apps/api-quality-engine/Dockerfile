# Multi-stage : build Maven puis distroless pour la runtime.
# Conforme CLAUDE.md §10.2 (images distroless, surface d'attaque minimale).

# -----------------------------------------------------------------------------
# Stage 1 : build
# -----------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Reglages Maven du depot (.mvn/maven.config) : patience du resolveur sur un
# registre qui bride (429). COPIE AVANT toute invocation de mvn, sinon la
# construction d'image reste au defaut de trente secondes alors que le poste
# et la CI, eux, lisent bien ce fichier.
COPY .mvn/ .mvn/
COPY pom.xml ./
COPY apps/api-core/pom.xml apps/api-core/
COPY apps/api-quality-engine/pom.xml apps/api-quality-engine/
# Maven valide TOUS les <modules> du pom parent au chargement du réacteur :
# chaque module référencé doit avoir son pom présent (placeholder suffisant
# pour les modules non construits). Tenir cette liste synchronisée avec
# <modules> de /pom.xml.
COPY libs/industry-commons/pom.xml libs/industry-commons/
COPY libs/security-commons-crypto/pom.xml libs/security-commons-crypto/
# Gabarit commun des courriels (libs/mail-commons) : le reacteur lit TOUS les
# modules declares au pom parent, meme avec -pl/-am. Un pom manquant ici et la
# construction s'arrete sur « Child module does not exist ».
COPY libs/licensing/pom.xml libs/licensing/
COPY libs/mail-commons/pom.xml libs/mail-commons/
COPY libs/keycloak-spi-ldap/pom.xml libs/keycloak-spi-ldap/
COPY apps/api-iot-hub/pom.xml apps/api-iot-hub/
COPY apps/blockchain-service/pom.xml apps/blockchain-service/

RUN mvn -B -ntp -pl apps/api-quality-engine -am dependency:go-offline || true

# -am construit aussi les dépendances réacteur du module : security-commons-crypto
# (signatures hybrides ML-DSA) a besoin de ses sources.
COPY libs/security-commons-crypto/src libs/security-commons-crypto/src
# Édition et licence on-premise (ADR 0082), avec ses clés publiques épinglées.
COPY libs/licensing/src libs/licensing/src
COPY libs/mail-commons/src libs/mail-commons/src
COPY apps/api-quality-engine/src apps/api-quality-engine/src
# `-U` FORCE LA RETENTATIVE D'UNE RESOLUTION DEJA ECHOUEE.
# Le pre-telechargement ci-dessus est TOLERANT (`|| true`) : s'il ne joint pas
# Central, l'image se construit quand meme. Mais son echec laisse dans ~/.m2 un
# marqueur « absent de central », et Maven refuse alors de redemander l'artefact
# -- « resolution is not reattempted until the update interval of central has
# elapsed or updates are forced ». La patience du resolveur (.mvn/maven.config)
# n'y change rien : la seconde invocation n'emet aucune requete. Le 02/12/2026,
# c'est ainsi que le POM parent est devenu introuvable alors qu'il est bien
# publie, et que l'image n'a pas ete poussee.
RUN mvn -B -ntp -U -pl apps/api-quality-engine -am package -DskipTests

# -----------------------------------------------------------------------------
# Stage 2 : runtime (Chainguard JRE)
# -----------------------------------------------------------------------------
# Base CHAINGUARD et non distroless Google (CLAUDE.md §10.2 admet les deux).
#
# La base distroless/java21-debian12 accumulait des CVE que nous ne pouvions PAS
# corriger : sans gestionnaire de paquets, on ne peut qu'attendre un rebuild
# amont. Mesure du 2026-09-01 par scan direct : liblcms2 toujours en 2.14-2 alors
# que +deb12u1 existait depuis un mois, plus libexpat1 arrivé entre-temps — soit
# deux CVE Hautes bloquant la CD, et trois autres sans correctif. La même image
# scannée le même jour : Chainguard rend ZÉRO.
#
# C'est la décision déjà prise le 2026-08-02 pour les trois images Python, pour
# les mêmes symptômes : on change de base plutôt que de reconduire des exceptions
# sur un socle en retard.
#
# JDK 26 alors que le projet cible Java 21 : le tier public de Chainguard ne
# publie que `latest`. Vérifié AVANT de changer, pas après — le jar Java 21 a été
# démarré sur cette JVM avec un PostgreSQL réel : 122 migrations Flyway
# appliquées, métamodèle Hibernate initialisé, Tomcat en écoute, application
# démarrée. Aucun avertissement de compatibilité.
FROM cgr.dev/chainguard/jre:latest
WORKDIR /app

COPY --from=build /workspace/apps/api-quality-engine/target/*.jar /app/app.jar

EXPOSE 8082
# UID numérique : l'image n'a pas de shell pour résoudre un nom, et c'est
# ce que Kubernetes vérifie pour `runAsNonRoot`.
USER 65532:65532

ENTRYPOINT ["/usr/bin/java", "-XX:+UseZGC", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
