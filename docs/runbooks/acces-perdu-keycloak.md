# Runbook — reprendre un accès perdu sur la préproduction

> CLAUDE.md §10.2 (Keycloak) · §11 (sécurité) · §16 (modèle de rôles).

Un compte dont le mot de passe est perdu sur `preprod.qualitos.openlabconsulting.com`.
Ce runbook sert à **diagnostiquer avant d'agir** — plusieurs causes très
différentes produisent le même écran — puis à rendre l'accès.

> ⚠️ **Ne retentez pas au hasard.** La protection anti-force-brute du realm
> verrouille à **10 échecs** (`failureFactor`), par paliers d'une minute
> (`waitIncrementSeconds`) plafonnés à **15 minutes** (`maxFailureWaitSeconds`).
> Chaque essai à l'aveugle rapproche du verrou, et un verrou empêche de tester
> la correction.

## 1. Lire ce que Keycloak dit vraiment

Les journaux nomment la cause. C'est la seule étape qui évite de corriger le
mauvais problème.

```bash
ssh preprod-qualitos \
  "kubectl logs -n qualitos-preprod deploy/keycloak --since=1h \
   | grep -E 'LOGIN_ERROR|RESET_PASSWORD' | tail -20"
```

| `error=` | Ce que c'est | Où aller |
| -------- | ------------ | -------- |
| `invalid_user_credentials` | mot de passe (ou code OTP) refusé | §3 puis §4 |
| `user_not_found` | **l'identifiant saisi n'existe pas** — faute de frappe sur l'adresse | vérifier l'adresse, rien d'autre |
| `user_temporarily_disabled` | verrou anti-force-brute en cours | attendre, au plus 15 min |
| `invalid_authentication_session` | **la page d'authentification avait expiré** : rien n'a été évalué | reprendre en navigation privée |
| `email_send_failed` | l'envoi de courriels du realm ne fonctionne pas | §5 |

`invalid_authentication_session` est le piège : on croit que le code OTP est
refusé alors qu'il n'a jamais été lu. Il arrive dès qu'un onglet reste ouvert
trop longtemps sur l'écran de connexion. **Toute reprise se fait dans une
fenêtre de navigation privée**, d'un seul trait.

## 2. Éliminer les fausses pistes

**Le mot de passe n'expire pas.** Le realm `qualitos` ne porte aucune politique
d'expiration — à vérifier plutôt que supposer :

```bash
ssh preprod-qualitos \
  'kubectl exec -n qualitos-preprod deploy/postgres -c postgres -- \
   sh -c "psql -U \$POSTGRES_USER -d keycloak -A -t \
     -c \"SELECT password_policy FROM realm WHERE name='"'"'qualitos'"'"'\""'
```

Une politique d'expiration se verrait par `forceExpiredPasswordChange(N)`, et
Keycloak poserait alors l'action requise `UPDATE_PASSWORD` sur le compte. Sans
cette action, l'expiration n'est pas la cause.

**Un code OTP qui ne passe jamais** vient presque toujours d'une dérive
d'horloge. Comparer les trois :

```bash
date -u +%H:%M:%S
ssh preprod-qualitos \
  'date -u +%H:%M:%S; kubectl exec -n qualitos-preprod deploy/keycloak -- date -u +%H:%M:%S'
```

Au-delà de ~30 s d'écart, le code est hors de la fenêtre TOTP. Si les horloges
serveur concordent, regarder celle du téléphone.

## 3. Ce que l'on peut lire sans rien casser

Les identifiants enregistrés sur un compte, **sans jamais lire les secrets** :

```bash
ssh preprod-qualitos \
  'kubectl exec -n qualitos-preprod deploy/postgres -c postgres -- \
   sh -c "psql -U \$POSTGRES_USER -d keycloak -A -F\"|\" \
     -c \"SELECT c.type, to_char(to_timestamp(c.created_date/1000),'"'"'YYYY-MM-DD'"'"') \
          FROM credential c JOIN user_entity u ON u.id=c.user_id \
         WHERE u.username='"'"'<adresse>'"'"'\""'
```

Deux lignes (`password` + `otp`) signifient que le second facteur est exigé.

## 4. Rendre l'accès

**Par la console d'administration, jamais en base.** Écrire dans les tables de
Keycloak contourne son API et laisse son cache de realm désynchronisé, ce qui
oblige à redémarrer l'authentification de la préproduction.

Le mot de passe d'administration se lit comme indiqué dans
`.credentials-local.md`, section « Consoles d'administration — préproduction ».

1. *Users* → le compte → *Credentials* → *Reset password* ;
2. **c'est la personne concernée qui saisit son mot de passe** : 12 caractères,
   une majuscule, une minuscule, un chiffre ;
3. reprise de la connexion en navigation privée.

Si le compte est verrouillé, le verrou se lève aussi depuis la console
(*Users* → le compte → *Sessions* / attack detection), ou en attendant les
15 minutes.

## 5. La porte de secours — et pourquoi elle était murée

Au 2026-12-02, la table `realm_smtp_config` du realm `qualitos` était **vide** :
aucun serveur d'envoi. « Mot de passe oublié » échouait donc systématiquement
(`SEND_RESET_PASSWORD_ERROR` / `email_send_failed`), et un compte dont le mot de
passe était perdu n'avait **aucun recours autonome**.

Le cluster héberge un `mailpit` (service `mailcatcher`, SMTP `1025`, interface
`8025`). À renseigner dans *Realm settings* → *Email* :

| Champ | Valeur |
| ----- | ------ |
| Host | `mailcatcher` |
| Port | `1025` |
| From | `no-reply@qualitos.fr` |
| From display name | `QualitOS préproduction` |
| Authentication / SSL / StartTLS | décochés |

Puis *Test connection*.

### Lire les courriels — sans exposer la boîte

`mailcatcher` n'a **volontairement pas d'ingress**, et il ne doit pas en avoir un
sans authentification : cette boîte reçoit **tous** les courriels de la
préproduction, **liens de réinitialisation de mot de passe compris**. Un ingress
ouvert donnerait à quiconque connaît l'URL le moyen de prendre n'importe quel
compte. La boîte se lit par un tunnel, le temps de la consultation :

```bash
# terminal 1 — sur le serveur
ssh preprod-qualitos \
  'kubectl port-forward -n qualitos-preprod svc/mailcatcher 8025:8025 --address 127.0.0.1'

# terminal 2 — depuis le poste
ssh -N -L 8025:127.0.0.1:8025 preprod-qualitos
# puis http://127.0.0.1:8025
```

Si un accès permanent devient nécessaire, il passe par un ingress **avec
authentification** (secret géré comme les autres, §18.2.3), pas par une
exposition nue.
