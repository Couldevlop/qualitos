# ADR 0165 — Suggestions de rattachement de preuves entre normes

- **Statut** : Proposé
- **Date** : 2026-12-18
- **Portée** : `api-quality-engine`, module `standards.suggestion` (domaine, application,
  infrastructure, web ; migration V199, table `standard_evidence_suggestions`) ;
  `apps/web` (écran `/standards-suggestions`, choix du document de la GED dans le
  formulaire de liaison de preuve de la fiche d'adoption, entrée *Opérations ›
  Suggestions de preuves*)
- **S'appuie sur** : ADR 0094 (GED, objets compressés), ADR 0102 (routage du fournisseur
  d'IA par client, échec fermé), catalogue des correspondances entre clauses (V53, module
  `ims`)
- **Complété par** : ADR 0171 (analyse en arrière-plan, dépôt d'un fichier et décision
  depuis l'espace de la norme, « prouvé » et « suggéré en attente » par norme)

## Contexte

Un organisme certifié sur plusieurs normes dépose souvent la même pièce pour des clauses
qui se répondent : la politique qualité (ISO 9001 §5.2) et la politique
environnementale (ISO 14001 §5.2) en sont l'exemple type. Le Standards Hub mesure chaque
norme avec ses propres preuves, et la co-couverture IMS rapproche les clauses sans
transférer de preuve. Il restait à proposer, au moment où une preuve documentaire est
déposée, de la compter aussi pour les clauses équivalentes des autres normes adoptées,
sans jamais le faire à la place d'une personne.

Décisions des fondateurs reprises ici :

1. Une table et un module propres. Le calcul d'alignement et les preuves
   (`RequirementEvidence`) ne changent pas : accepter crée des preuves ordinaires par le
   service existant, une par exigence de la clause cible.
2. « Accepter comme partielle » est une acceptation : elle crée les preuves, avec une note
   qui dit qu'elle est partielle et ce qui manque.
3. Le contenu se lit dans la version du document de la GED : texte saisi, ou fichier
   (PDF par PDFBox, `.docx` par POI), page par page quand le format le permet. Seule une
   preuve de type DOCUMENT dont la version se résout produit des suggestions.
4. L'IA ne passe que par `AiGatewayClient.complete` (fournisseur du client, échec fermé).
   Sa réponse est un JSON strict, lu et validé, et ne porte que sur les paires candidates
   qu'on lui a données.

## Décision

**Candidats.** Seuls les liens du catalogue « Équivalente » (dans les deux sens) et
« Couvre » (de la source vers la cible) vers une clause d'une autre norme **adoptée et non
retirée** ouvrent une suggestion. Un lien « Liée » est trop faible : il est conservé
(`NOT_PROPOSED`) pour que l'écran dise « Aucune suggestion pour : … », sans appel à l'IA.
Une paire déjà proposée pour la même preuve n'est pas reproposée (contrainte unique en
base).

**Analyse.** Proposée dans le formulaire de liaison et lancée par le navigateur juste
après le rattachement d'une preuve documentaire
(`POST /api/v1/standards/evidence-suggestions/analyze`). Le rattachement est acquis
avant : un échec de l'IA ne l'annule pas. Depuis l'ADR 0171, la demande rend la main
tout de suite (202) et l'analyse tourne en arrière-plan : mesurée en préproduction à
182 s pour un long document, elle dépassait la limite de 60 s de l'ingress. Le travail de
fond n'ouvre pas de transaction, parce qu'il attend l'IA ; chaque écriture se fait dans
la transaction du dépôt. Le document est lu dans sa version en vigueur (publiée), à défaut la plus récente,
dont le statut est affiché. Le texte envoyé tient sous le plafond du garde-fou IA
(`qualitos.ai.guard.max-prompt-chars`, invite système comprise) et sous celui de
l'ai-service ; un document plus long n'est lu qu'en tête, et la suggestion le dit.
Un PDF se lit en une seule passe, limitée à 500 pages ; un fichier qui dépasse le plafond
de lecture (64 Mo) une fois décompressé n'est pas lu. Pendant l'extraction, chaque flux
traité (contenu de page, formulaire, groupe de transparence, glyphe Type3, apparence
d'annotation, et pour une police son programme, sa table /ToUnicode, sa CMap embarquée et
ceux de sa police descendante) est mesuré décompressé avant d'être traité, à chaque usage :
un formulaire appelé mille fois compte mille fois. Une police se compte quand PDFBox la
décode : une police indirecte à son chargement, dans un cache de ressources à références
fortes installé pour la durée de l'extraction, donc une seule fois ; une police directe
(`Tf`), une police indirecte de ressources construites sans ce cache (certaines ressources
de formulaire, de motif ou de Type3) et une police portée par un état graphique (`gs`),
que PDFBox recrée à chaque usage, à chaque usage. Au-delà de 64 Mo cumulés, d'une imbrication de plus de 10 niveaux, de 15 secondes
ou d'un filtre autre que Flate, LZW, ASCII85, ASCIIHex et RunLength, le fichier n'est pas
lu. Le plafond mémoire de PDFBox (32 Mo), la taille maximale du fichier et le nombre
maximal de pages restent le filet global.

Vecteurs résiduels, connus et non poursuivis : les flux d'objets et de références croisées
que l'analyseur de PDFBox décompresse pour lire les objets du fichier ne sont pas
comptés dans le budget (seuls la taille du fichier et le plafond mémoire les bornent) ; la
limite de temps est vérifiée entre deux opérateurs et pendant chaque décompression
mesurée, pas au milieu de l'analyse d'un programme de police ou d'une CMap par PDFBox ;
les motifs de pavage, les apparences d'annotation et le rendu des glyphes ne sont pas
exécutés par l'extraction de texte de PDFBox 3.0.5 — s'ils l'étaient, les apparences et
les glyphes Type3 sont déjà bornés, les motifs ne le seraient pas. Le texte
et le titre du document sont neutralisés (caractères de contrôle, chevrons doublés)
avant d'entrer dans l'invite : ils ne peuvent pas fermer le bloc du document.

**Validation de la réponse.** Une réponse sur une clé inconnue ou en double est ignorée ;
un verdict « ne convient pas » ne crée rien ; un passage cité introuvable dans le texte
lu écarte la réponse (on ne montre jamais une citation inventée). La page du passage est
celle du texte où il a été retrouvé, et n'existe que pour un PDF. La confiance affichée
est celle de l'IA, non celle du catalogue (l'ADR 0175 ajoute l'indice du catalogue, à part). Une clause que l'IA a lue sans que rien n'en
sorte est consignée pour cette preuve et cette version du document
(`standard_evidence_unproposed_analyses`) : une nouvelle analyse ne la resoumet pas à
l'IA, faute de quoi chacun pourrait épuiser le quota IA du client (ADR 0017). Ce registre
ne porte ni verdict ni justification, ne s'affiche pas et ne compte nulle part ; une
nouvelle version du document se réanalyse.

**Révision du 2026-12-28 — citations.** Le modèle ajoute parfois une référence entre
parenthèses après sa citation (« (§1) », « (1. Objet et champ d'application) ») : elle est
retirée avant la recherche et n'est pas affichée ; le reste doit toujours se trouver mot
pour mot. Quand l'IA conclut « convient » ou « partiel » sur une citation introuvable, la
réponse reste écartée, mais la clause n'est plus consignée : c'est la citation qui est en
défaut, pas le document. Une nouvelle analyse peut donc la resoumettre ; les plafonds de
débit et de quota de l'ADR 0017 bornent seuls ce cas.

**Décision humaine.** Accepter (verdict « Convient » seulement), accepter comme partielle,
ou refuser avec un motif obligatoire : contenu insuffisant, hors périmètre, autre. Les
gestes sont réservés à QUALITY_MANAGER, DIRECTOR_QUALITY, ADMIN_TENANT, SUPER_ADMIN ;
l'analyse et la lecture sont ouvertes à tout utilisateur authentifié du client. Les
transitions sont des méthodes de l'agrégat ; accepter vérifie que la preuve d'origine
existe encore, puis rattache le document à chaque exigence de la clause cible qui ne le
porte pas déjà. Deux décisions simultanées sur la même suggestion ne peuvent aboutir
toutes deux (verrou optimiste) : la seconde reçoit un 409 et ce qu'elle avait posé est
annulé. Chaque décision est inscrite au journal d'audit : qui, quand, motif,
document, version, empreinte du contenu, nombre de preuves créées.

**Conformité.** Une suggestion en attente ne compte pas. L'écran montre la part prouvée
(exigences couvertes ÷ exigences, sur les normes adoptées, ou la norme filtrée) et les
points que les suggestions en attente pourraient ajouter (exigences encore non couvertes
des clauses cibles en attente). La même mesure se lit norme par norme dans la fiche
d'adoption et en tête de la matrice des exigences du SMI (ADR 0171).

## Conséquences

- Aucun drapeau de module : le Standards Hub n'en a pas, l'écran suit le module
  `standards` du menu.
- Un document long n'est jugé que sur sa tête. Un `.docx` ou un texte saisi n'a pas de
  numéro de page.
- La GED n'était pas désignable depuis le formulaire de preuve : le choix d'un document y
  est ajouté, faute de quoi aucune preuve documentaire ne pointerait vers un contenu.

## Vérification

- Domaine en JUnit nu (sélection des candidats, transitions, localisation du passage),
  application sur ports simulés, adaptateurs en Mockito, persistance et contraintes sur
  PostgreSQL réel (Testcontainers), contrôleur en `@WebMvcTest` (rôles, 400, 404, 409).
- `HexagonalArchitectureTest` garde les dépendances du module.
- Écran et formulaire couverts en Karma.
