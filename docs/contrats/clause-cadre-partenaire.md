# Projet — à faire relire par un juriste

> **Projet de travail, sans valeur contractuelle en l'état.** Il décrit ce que le
> logiciel permet et garantit aujourd'hui ; la rédaction juridique est à
> reprendre par un juriste. Les trois points qui relevaient d'une décision des
> fondateurs ont été tranchés le 12 décembre 2026 (§7).

# Clause cadre — accès de l'éditeur et des consultants partenaires aux données d'un client

Cette clause s'insère dans le contrat entre **[éditeur]** (« l'Éditeur ») et
chaque client (« le Client »), et, en miroir, dans le contrat entre l'Éditeur et
chaque cabinet partenaire (« le Partenaire »).

## 1. Principe

Personne en dehors du Client n'accède à ses données sans que le Client l'ait
décidé, pour une durée bornée, avec une trace qu'il peut consulter. Cela vaut
pour le support de l'Éditeur comme pour les consultants d'un Partenaire.

## 2. Comment l'accès est donné

L'accès passe par une **session déléguée** (ADR 0158) :

- le Client autorise un cabinet, ou le support de l'Éditeur, au titre d'une
  mission identifiée ;
- un consultant nommé de ce cabinet ouvre une session chez le Client, avec une
  portée :
  - **lecture** (`READ`) : il agit avec les droits d'un **auditeur** du
    Client : il consulte, il ne modifie rien ;
  - **intervention** (`INTERVENE`) : il agit avec les droits d'un **manager
    qualité** du Client ;
- la session a une échéance ; le Client peut la révoquer à tout moment ; elle
  cesse de servir dès sa révocation ;
- certaines surfaces restent fermées en session déléguée quelle que soit la
  portée : gestion des droits, clés d'API, webhooks, modules, console de la
  plateforme ;
- chaque lecture et chaque écriture faite en session déléguée est inscrite dans
  la piste d'audit **du Client**, au nom du consultant et de son cabinet.

**Disponibilité** : cette fonction est livrée sur une branche de développement
et n'est pas encore en service. Elle ne concerne que la plateforme SaaS ; sur
une installation sur site, il n'y a pas d'accès distant de l'Éditeur ni des
Partenaires.

## 3. Engagements du Partenaire

- N'ouvrir une session que pour la mission autorisée, et la fermer à son terme.
- Ne faire entrer que des consultants nommés, dont la liste est tenue à jour
  auprès de l'Éditeur.
- Exiger de ses consultants le second facteur à la connexion (il est imposé par
  la plateforme au rôle `consultant`, ADR 0159).
- Ne pas extraire de données du Client au-delà de ce que la mission exige ; ne
  pas les réutiliser pour un autre client.
- Signaler à l'Éditeur et au Client, sous **[24 heures]**, toute compromission
  d'un compte de consultant.
- Être, pour les données du Client, **[sous-traitant du Client / sous-traitant
  ultérieur de l'Éditeur]** — qualification à arrêter par le juriste — et signer
  l'engagement correspondant.

## 4. Engagements de l'Éditeur

- N'utiliser la session déléguée de son support que sur demande du Client ou
  pour un ticket ouvert par lui.
- Conserver la piste d'audit des sessions déléguées **[durée]**.
- Retirer à un Partenaire la possibilité d'ouvrir des sessions dès la fin de
  son contrat de partenariat.

## 5. Ce que le Client garde en main

- Autoriser ou non un cabinet ; retirer cette autorisation.
- Révoquer une session en cours.
- Consulter la piste d'audit des sessions.

## 6. Responsabilité

[À rédiger : répartition de la responsabilité entre l'Éditeur, le Partenaire et
le Client pour un dommage causé en session déléguée.]

## 7. Décisions des fondateurs (12 décembre 2026)

- **(a) Le sens de « contributeur ».** Un contributeur est une personne qui agit
  **pour le compte d'un Client**. Ce n'est pas un rôle de plus : il agit dans une
  session déléguée, avec les droits que lui donne sa portée (§2).
- **(b) Rapports aux couleurs du Partenaire.** Un rapport remis au Client **peut**
  porter la marque du Partenaire. Cette décision revient sur le refus de
  l'ADR 0125 ; elle est portée par l'ADR 0160, rédigé en parallèle.
- **(c) Ancrage blockchain sur site.** Il **est fourni** sur une installation sur
  site, par un relevé scellé (ADR 0161). Le serveur du Client signe et chaîne
  ses reçus d'ancrage. Il exporte un relevé fait d'empreintes seulement, sans
  donnée du Client. L'Éditeur en inscrit le sceau au consortium. Un auditeur
  vérifie le relevé hors du serveur, avec OpenSSL, puis interroge le registre.
  L'ADR 0161 est porté par la branche `feat/onprem-ancrage-blockchain`, non
  encore fusionnée : l'engagement vaut à sa livraison.
