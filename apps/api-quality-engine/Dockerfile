# Multi-stage : build Maven puis distroless pour la runtime.
# Conforme CLAUDE.md §10.2 (images distroless, surface d'attaque minimale).

# -----------------------------------------------------------------------------
# Stage 1 : build
# -----------------------------------------------------------------------------
# PROVENANCE DU JAR : construit ici, ou apporte deja construit.
#
# POURQUOI CE CHOIX EXISTE. Cette image telechargeait tout l arbre Maven A
# FROID, dans Docker, a chaque construction : des centaines de requetes en
# rafale vers Maven Central, qui finit par repondre « 429 Too Many Requests ».
# Trois incidents en deux semaines, de plus en plus couteux :
#   23/11/2026 -- le POM parent introuvable, image non publiee, le moteur de
#                 qualite cinquante minutes sans conteneur. Reponse : allonger
#                 la patience du resolveur (.mvn/maven.config).
#   02/12/2026 -- rebelote : le pre-telechargement tolerant laissait un
#                 marqueur « absent » qui empechait la seconde tentative.
#                 Reponse : `-U` sur l invocation qui construit.
#   05/12/2026 -- rebelote encore, sur DEUX chemins a la fois (le controle de
#                 performance et la publication des images). L etape a consomme
#                 ses 316 secondes de patience et Central repondait toujours
#                 429 : la patience ne reglera pas un bridage de registre.
#
# La cause n est pas la patience, c est le VOLUME de requetes a froid. Or la
# chaine construit DEJA ces jars, un job plus tot, avec un cache Maven chaud :
# les reconstruire ici ne faisait que redemander a Central ce qu on avait deja.
#
#   JAR_SOURCE=build     (defaut) le jar se construit ici, depuis les sources.
#                        C est ce que fait un poste de developpement, une
#                        installation sur site, et le scan d images de
#                        `develop` -- ce chemin reste donc exerce.
#   JAR_SOURCE=prebuilt  le jar vient du contexte, sous ci/jar/. La chaine l y
#                        depose depuis l artefact du job de construction ;
#                        aucune requete n est emise vers Central.
#
# Le jar livre est alors EXACTEMENT celui que les tests ont valide, au meme
# commit et dans le meme run -- ce qui vaut mieux qu une seconde compilation
# dont rien ne garantit qu elle produit le meme binaire.
ARG JAR_SOURCE=build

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
COPY libs/tenant-footprint/pom.xml libs/tenant-footprint/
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
COPY libs/tenant-footprint/src libs/tenant-footprint/src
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

# Un chemin UNIQUE, commun aux deux provenances.
RUN cp apps/api-quality-engine/target/*.jar /app.jar

# LE JAR APPORTE, deja construit par le job de construction de la chaine.
# `scratch` ne porte rien d autre : cette etape n est qu un support pour le
# fichier. Si le jar manque, la construction echoue ICI et bruyamment -- on ne
# retombe jamais en silence sur une recompilation, sous peine de reveiller le
# 429 sans que personne ne s en apercoive.
FROM scratch AS prebuilt
COPY ci/jar/api-quality-engine.jar /app.jar

# La provenance retenue. BuildKit ne construit que les etapes qu il atteint :
# avec le defaut, l etape `prebuilt` ci-dessus n est jamais evaluee et le jar
# apporte n a pas a exister.
FROM ${JAR_SOURCE} AS jar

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

COPY --from=jar /app.jar /app/app.jar

EXPOSE 8082
# UID numérique : l'image n'a pas de shell pour résoudre un nom, et c'est
# ce que Kubernetes vérifie pour `runAsNonRoot`.
USER 65532:65532

# -XX:UseAVX=2 : AVX-512 désactivé, le décodeur Base64 de l'OpenJDK 17.0.6+ est
# fautif sur les processeurs AVX-512 VBMI (Ice Lake, Zen 4 et suivants). Image x86-64 seulement.
ENTRYPOINT ["/usr/bin/java", "-XX:UseAVX=2", "-XX:+UseZGC", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
