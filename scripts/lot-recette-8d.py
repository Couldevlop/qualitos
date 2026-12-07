# -*- coding: utf-8 -*-
"""Cinq écarts pour la recette du traitement 8D, chacun dans un état distinct.

POURQUOI CINQ, ET CEUX-LÀ. Une recette du 8D a besoin de voir chaque discipline
dans l'état où elle pose problème, et un lot de cinquante écarts noie justement
cela. Ces cinq-ci couvrent les quatre situations que les écrans traitent
différemment, et rien d'autre :

  1. **Endiguement seul** — une action de protection, et aucune action
     corrective. Elle se lit au D3, elle est EXCLUE du D6 (sa preuve se dépose
     sur sa ligne du D3), et elle retient la clôture par le motif
     `CONTAINMENT_ONLY` : on a protégé le client sans retirer la cause.

  2 et 4. **Actions à mener**, l'une sur un écart EXTERNE, l'autre sur un
     écart INTERNE. L'action court encore : c'est le cas qui alimente le
     bandeau de blocage — une ligne par action, et le refus de résoudre.

  3 et 5. **En attente du verdict d'efficacité**, externe et interne. L'action
     est faite, elle a promis une vérification, et l'écart est résolu : c'est
     l'état où le verdict se rend, au D5 ou au D7, et où le D8 offre ensuite de
     rouvrir l'action si le résultat ne tient pas.

EXTERNE ET INTERNE SE RECETTENT SÉPARÉMENT parce qu'ils n'ouvrent pas le même
écran : l'écart externe est une réclamation client, l'interne un constat
d'atelier, et seuls les premiers portent client et lot.

PAR L'API, ET NON EN BASE. Un `INSERT` direct produirait des lignes que
l'application n'aurait jamais acceptées : statuts incohérents, aucune CAPA
déduite, aucun événement d'audit. Ces écarts passent par les mêmes portes qu'un
utilisateur, donc par les mêmes refus — et la sortie vaut relevé de
fonctionnement autant que jeu de données.

REJOUABLE : les références sont attribuées par le serveur, rien n'est unique
côté script. Un second passage ajoute cinq écarts de plus.

Usage (moteur démarré, Keycloak debout) :

    python scripts/lot-recette-8d.py
    python scripts/lot-recette-8d.py --api https://preprod.exemple/api \\
        --keycloak https://preprod.exemple/auth --utilisateur demo --secret ...
"""
import argparse
import os
import sys
import time
from datetime import date, datetime, timedelta, timezone

# LA CONSOLE WINDOWS EST EN CP1252 : un caractere absent de cette table fait
# echouer le `print`, donc le script entier, au milieu d'un lot -- et
# l'affichage de l'erreur, qui porte la meme etiquette, echoue a son tour, ce
# qui masque la cause. L'encodage de la console est conserve ; seuls les
# caracteres qu'elle ignore sont remplaces. Un relevé ne meurt pas de ce
# qu'il raconte.
try:
    sys.stdout.reconfigure(errors='replace')
    sys.stderr.reconfigure(errors='replace')
except (AttributeError, ValueError):            # pragma: no cover - vieux Python
    pass

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from qualitos_api import Client, jeton   # noqa: E402


def maintenant(decalage_jours=0):
    return (datetime.now(timezone.utc) + timedelta(days=decalage_jours)) \
        .strftime('%Y-%m-%dT%H:%M:%SZ')


def jour(decalage_jours=0):
    return (date.today() + timedelta(days=decalage_jours)).isoformat()


# ---------------------------------------------------------------------------
# Les cinq fiches. `etat` dit jusqu'où la chaîne est menée ; `nature` dit ce
# que porte l'unique action du dossier — une CAPA EST une action (ADR 0135).
# ---------------------------------------------------------------------------

ECARTS = [
    {
        'cle': 'endiguement',
        'etat': 'endigue',
        'nature': 'CONTAINMENT',
        'origine': 'INTERNAL',
        'categorie': 'PRODUCT',
        'severite': 'MAJOR',
        'zone': 'Expédition',
        'titre': 'Lot 24-118 bloqué : cote d épaulement hors tolérance',
        'constat': "Au contrôle final du lot 24-118 (420 pièces), l épaulement "
                   "mesure 12,42 mm pour 12,30 +/- 0,05. Trois pièces sur dix "
                   "contrôlées sont hors tolérance. Le lot est consigné en "
                   "zone de retenue ; la cause n est pas connue.",
        'action': 'Consigner le lot 24-118 et trier les 420 pièces à 100 %',
        'cause': None,
        'critere': None,
    },
    {
        'cle': 'externe-a-mener',
        'etat': 'a_mener',
        'nature': 'CORRECTIVE',
        'origine': 'EXTERNAL',
        'categorie': 'PRODUCT',
        'severite': 'MAJOR',
        'zone': None,
        'titre': 'Réclamation client : étiquettes illisibles après transport',
        'constat': "Le client signale que l étiquetage de 60 cartons de la "
                   "livraison du 12 est effacé à réception. Les cartons ont "
                   "voyagé sous bâche par temps humide.",
        'action': 'Remplacer l étiquette papier par une étiquette polypropylène',
        'cause': 'Support d étiquette non adapté à l humidité du transport',
        'critere': None,
    },
    {
        'cle': 'externe-a-verifier',
        'etat': 'a_verifier',
        'nature': 'CORRECTIVE',
        'origine': 'EXTERNAL',
        'categorie': 'PROCESS',
        'severite': 'CRITICAL',
        'zone': None,
        'titre': 'Réclamation client : retard de livraison récurrent sur la ligne B',
        'constat': "Quatre livraisons sur six ont dépassé la date promise de "
                   "plus de trois jours sur le dernier trimestre. Le client a "
                   "demandé un plan d action écrit.",
        'action': 'Avancer le jalon de préparation de 48 h sur l ordonnancement ligne B',
        'cause': 'Jalon de préparation calé au plus tard, sans marge de reprise',
        'critere': 'Aucune livraison en retard de plus de 24 h pendant 30 jours',
    },
    {
        'cle': 'interne-a-mener',
        'etat': 'a_mener',
        'nature': 'CORRECTIVE',
        'origine': 'INTERNAL',
        'categorie': 'PROCESS',
        'severite': 'MAJOR',
        'zone': 'Atelier 2',
        'titre': 'Presse 4 : dérive du paramètre de pression entre deux réglages',
        'constat': "La carte de contrôle de la presse 4 montre sept points "
                   "consécutifs sous la moyenne. Le paramètre de pression "
                   "dérive entre deux réglages sans alarme.",
        'action': 'Poser un contrôle de pression en début de poste sur la presse 4',
        'cause': 'Aucune vérification du paramètre entre deux réglages',
        'critere': None,
    },
    {
        'cle': 'interne-a-verifier',
        'etat': 'a_verifier',
        'nature': 'CORRECTIVE',
        'origine': 'INTERNAL',
        'categorie': 'DOCUMENTATION',
        'severite': 'MAJOR',
        'zone': 'Atelier 1',
        'titre': 'Mode opératoire de l assemblage périmé au poste 3',
        'constat': "Le mode opératoire affiché au poste 3 porte l indice C, "
                   "révisé en 2024, alors que l indice en vigueur est le E. "
                   "Deux étapes de serrage ont changé entre les deux.",
        'action': 'Remplacer les modes opératoires affichés et poser un contrôle trimestriel',
        'cause': 'Aucun lien entre la révision documentaire et l affichage au poste',
        'critere': 'Aucun document périmé affiché lors des deux rondes suivantes',
    },
]


# ---------------------------------------------------------------------------
# L'équipe. Une personne se choisit dans l'annuaire, jamais en texte libre
# (ADR 0092). À défaut, le porteur du jeton se nomme lui-même, ce qui reste
# vrai.
# ---------------------------------------------------------------------------

def equipe_disponible(c):
    page = c.lit('/api/v1/directory/users?size=50', 'annuaire du client',
                 silencieux=True)
    membres = []
    for u in (page or {}).get('content', []):
        compte, nom = u.get('accountId'), (u.get('displayName') or u.get('email'))
        if compte and nom:
            membres.append({'accountId': compte, 'displayName': nom})
    if not membres:
        print('  (annuaire indisponible : les écarts seront pris en charge par %s seul)'
              % c.nom)
        membres = [{'accountId': c.sujet, 'displayName': c.nom}]
    else:
        print('  %d membres lus dans l annuaire' % len(membres))
    return membres


def equipe_de(membres, rang):
    """Deux personnes quand l annuaire le permet ; la première pilote."""
    if len(membres) == 1:
        return membres
    return [membres[(rang + i) % len(membres)] for i in range(2)]


# ---------------------------------------------------------------------------
# La chaîne, un pas par fonction. Un pas qui échoue arrête CET écart, pas les
# quatre autres : c'est ce qui rend la sortie lisible comme un relevé.
# ---------------------------------------------------------------------------

def declare(c, fiche, membres, rang):
    corps = {
        'title': fiche['titre'],
        'description': fiche['constat'],
        'category': fiche['categorie'],
        'severity': fiche['severite'],
        'origin': fiche['origine'],
        'detectedAt': maintenant(-3),
        'teamMembers': equipe_de(membres, rang),
    }
    if fiche['zone']:
        corps['zone'] = fiche['zone']
    return c.poste('/api/v1/nc', corps, 'écart %d — %s' % (rang + 1, fiche['cle']))


def met_en_analyse(c, nc, fiche):
    """La cause pressentie, quand l écart en a une.

    <p>L endiguement n en a PAS, et c est tout son intérêt : on protège le
    client avant de savoir pourquoi. Le sauter ici n est donc pas un oubli.
    """
    if not fiche['cause']:
        return True
    return c.poste('/api/v1/nc/%s/start-analysis' % nc['id'],
                   {'rootCause': fiche['cause']}, '  mise en analyse') is not None


def ouvre_action(c, nc, fiche, membres, rang):
    """L action unique du dossier (ADR 0088) — une CAPA EST une action."""
    pilote = equipe_de(membres, rang)[0]
    corps = {
        'title': fiche['action'],
        'description': "Traitement de l écart %s." % nc.get('reference', ''),
        # Le TYPE du dossier n est jamais CONTAINMENT : l endiguement est une
        # NATURE d action, pas un type de dossier (ADR 0088).
        'type': 'CORRECTIVE',
        'actionType': fiche['nature'],
        'criticity': 'HIGH' if fiche['severite'] == 'CRITICAL' else 'MEDIUM',
        'ownerId': pilote['accountId'],
        'ownerName': pilote['displayName'],
        # Une échéance D AVENIR, toujours : le module refuse une date passée,
        # et il a raison — une action ouverte en retard n a pas d échéance,
        # elle a un retard.
        'dueDate': jour(14),
    }
    # UNE PROMESSE DE VÉRIFICATION NE SE FAIT QUE SI ON COMPTE LA TENIR. Elle
    # n a de sens que sur l action corrective qu on ira mesurer : promise sur
    # un endiguement, elle rendrait le dossier infermable pour un verdict que
    # personne n a prévu de rendre.
    if fiche['critere']:
        corps.update({
            'verificationRequired': True,
            'verificationAssigneeId': pilote['accountId'],
            'verificationAssigneeName': pilote['displayName'],
            'effectivenessCriterion': fiche['critere'],
        })
    return c.poste('/api/v1/nc/%s/escalate-capa' % nc['id'], corps, '  action ouverte')


def mene_l_action(c, capa_id):
    """À faire -> en cours -> faite.

    <p>Deux appels, et non un saut direct à DONE : c est le chemin d un pilote,
    et celui qui écrit les deux transitions au journal. L état du dossier suit
    ses actions (ADR 0117) et passe à RESOLVED une fois la dernière faite.
    """
    dossier = c.lit('/api/v1/capa/cases/%s' % capa_id, '  relecture de l action')
    if not dossier or not dossier.get('actions'):
        return False
    action = dossier['actions'][0]
    for etat in ('IN_PROGRESS', 'DONE'):
        if c.patche('/api/v1/capa/cases/%s/actions/%s' % (capa_id, action['id']),
                    {'status': etat}, '  action -> %s' % etat) is None:
            return False
    return True


def entame_l_action(c, capa_id):
    """À faire -> en cours, et on s arrête là : l action COURT ENCORE.

    <p>C est l état qui alimente le bandeau de blocage, et donc celui qu on
    vient recetter : une action laissée « à faire » dirait qu on n a rien
    commencé, ce qui est un autre cas.
    """
    dossier = c.lit('/api/v1/capa/cases/%s' % capa_id, '  relecture de l action')
    if not dossier or not dossier.get('actions'):
        return False
    action = dossier['actions'][0]
    return c.patche('/api/v1/capa/cases/%s/actions/%s' % (capa_id, action['id']),
                    {'status': 'IN_PROGRESS'}, '  action -> IN_PROGRESS') is not None


def resout(c, nc, fiche):
    return c.poste('/api/v1/nc/%s/resolve' % nc['id'],
                   {'resolutionNote': 'Action menée : %s.' % fiche['action']},
                   '  écart résolu')


def traite(c, fiche, membres, rang):
    print('\n%d/5  %s' % (rang + 1, fiche['titre']))
    nc = declare(c, fiche, membres, rang)
    if not nc:
        return
    if not met_en_analyse(c, nc, fiche):
        return
    # `escalate-capa` rend l ECART, et non l action : son identifiant se lit
    # donc dans `capaCaseId`. Lire `id` donnerait celui de l écart, et tous
    # les appels suivants porteraient sur le mauvais objet -- en 404, ou pire,
    # en silence.
    apres = ouvre_action(c, nc, fiche, membres, rang)
    action_id = (apres or {}).get('capaCaseId')
    if not action_id:
        return

    if fiche['etat'] == 'endigue':
        # L endiguement COURT : on a consigné le lot, on n a pas fini de trier.
        entame_l_action(c, action_id)
        print('  -> endiguement seul, sans action corrective :'
              ' la clôture doit le refuser')
        return

    if fiche['etat'] == 'a_mener':
        entame_l_action(c, action_id)
        print('  -> action en cours : la résolution doit la nommer dans le bandeau')
        return

    # a_verifier : l action est menée à son terme, l écart est résolu, et le
    # verdict d efficacité reste à rendre.
    if not mene_l_action(c, action_id):
        return
    resout(c, nc, fiche)
    print('  -> en attente du verdict d efficacité : critère « %s »' % fiche['critere'])


def main():
    analyseur = argparse.ArgumentParser(description=__doc__)
    analyseur.add_argument('--api', default='http://localhost:8082')
    analyseur.add_argument('--keycloak', default='http://localhost:8080')
    analyseur.add_argument('--realm', default='qualitos')
    analyseur.add_argument('--client-id', default='qualitos-web')
    analyseur.add_argument('--utilisateur', default='demo')
    analyseur.add_argument('--secret', default='demo')
    analyseur.add_argument('--langue', default='fr')
    # Un compte protege par OTP voit son mot de passe refuse seul, et Keycloak
    # rend le meme message que pour un mot de passe faux. Le code vaut une
    # trentaine de secondes : il se saisit au lancement.
    analyseur.add_argument('--otp', default=None,
                           help='Code a six chiffres, si le compte porte un second facteur.')
    options = analyseur.parse_args()

    print('QualitOS — lot de recette 8D')
    print('API %s, utilisateur %s' % (options.api, options.utilisateur))
    print('5 écarts : 1 endiguement seul, 2 externes, 2 internes'
          ' (un à mener et un à vérifier de chaque côté)')

    try:
        acces = jeton(options.keycloak, options.realm, options.client_id,
                      options.utilisateur, options.secret, options.otp)
    except Exception as erreur:                          # noqa: BLE001
        sys.exit('Jeton impossible a obtenir (%s). Keycloak est-il joignable ?' % erreur)

    c = Client(options.api, acces, options.langue)
    membres = equipe_disponible(c)

    debut = time.time()
    for rang, fiche in enumerate(ECARTS):
        traite(c, fiche, membres, rang)

    print('\n--- relevé ---')
    print('%d appels acceptés, %d refus, en %.1f s'
          % (len(c.reussites), len(c.echecs), time.time() - debut))
    if c.echecs:
        print('\nRefus, à lire comme un relevé de fonctionnement :')
        for quoi, code, detail in c.echecs:
            print('  %-46s %s  %s' % (quoi, code, detail))
    return 1 if c.echecs else 0


if __name__ == '__main__':
    sys.exit(main())
