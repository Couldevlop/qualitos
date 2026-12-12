#!/usr/bin/env bash
# Bancs des scripts d'installation on-premise (ADR 0083). Bash pur, sans
# dépendance : un faux `kubectl` simule le cluster.
#
#   bash infra/onprem/tests/run-tests.sh
#
# Couvre : lecture de qualitos.conf (sans exécution de ce qu'il contient),
# images vers un registre miroir, lecture de la licence, valeurs du site,
# composants d'annuaire, rendu du realm on-premise, vérification des prérequis,
# mode léger docker-compose (faux `docker`), restauration d'un vidage.

set -uo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ONPREM="$(cd "$HERE/.." && pwd)"
ROOT="$(cd "$ONPREM/../.." && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

PASS=0
FAIL=0
check() {
  local name="$1"; shift
  if "$@"; then PASS=$((PASS + 1)); printf '  ok   %s\n' "$name"
  else FAIL=$((FAIL + 1)); printf '  ÉCHEC %s\n' "$name" >&2; fi
}
eq() { [ "$1" = "$2" ] || { printf '    attendu « %s », obtenu « %s »\n' "$2" "$1" >&2; return 1; }; }
contains() { case "$1" in *"$2"*) return 0 ;; *) printf '    « %s » absent de :\n%s\n' "$2" "$1" >&2; return 1 ;; esac; }
lacks() { case "$1" in *"$2"*) printf '    « %s » ne devrait pas apparaître\n' "$2" >&2; return 1 ;; *) return 0 ;; esac; }

PY="$(command -v python3 || command -v python)"

# shellcheck source=../lib.sh
. "$ONPREM/lib.sh"

# ---------------------------------------------------------------------------
echo "qualitos.conf"
cat > "$WORK/site.conf" <<'CONF'
# commentaire
QOS_HOST=qualitos.acme.local
QOS_NAMESPACE="qualitos"
QOS_ADMIN_EMAIL='dsi@acme.local'
QOS_REGISTRY=registry.acme.local/qualitos
QOS_STORAGE_CLASS=depuis-le-fichier
QOS_INJECTION=$(touch PWNED)
ceci n'est pas une affectation
CONF
(
  cd "$WORK" || exit 1
  export QOS_STORAGE_CLASS=depuis-l-environnement
  qos_load_conf "$WORK/site.conf" 2>"$WORK/warn.txt"
  check "lit les affectations" eq "$QOS_HOST" qualitos.acme.local
  check "retire les guillemets doubles" eq "$QOS_NAMESPACE" qualitos
  check "retire les guillemets simples" eq "$QOS_ADMIN_EMAIL" dsi@acme.local
  check "l'environnement l'emporte sur le fichier" eq "$QOS_STORAGE_CLASS" depuis-l-environnement
  check "n'exécute rien de ce que contient le fichier" test ! -e "$WORK/PWNED"
  check "garde la valeur littérale" eq "$QOS_INJECTION" '$(touch PWNED)'
  check "signale les lignes ignorées" contains "$(cat "$WORK/warn.txt")" "ceci n'est pas"
  export QOS_A=x; unset QOS_B
  check "qos_require accepte une variable posée" qos_require QOS_A
  check "qos_require refuse une variable vide" bash -c ". '$ONPREM/lib.sh'; qos_require QOS_B 2>/dev/null; [ \$? -ne 0 ]"
)
check "un fichier absent est refusé" bash -c ". '$ONPREM/lib.sh'; ! qos_load_conf '$WORK/absent.conf' 2>/dev/null"

# ---------------------------------------------------------------------------
echo "registre miroir"
check "image officielle → library/"        eq "$(qos_mirror_ref postgres:17-alpine reg.local)" reg.local/library/postgres:17-alpine
check "image d'un registre tiers"          eq "$(qos_mirror_ref quay.io/keycloak/keycloak:25.0 reg.local/)" reg.local/keycloak/keycloak:25.0
check "image d'organisation Docker Hub"    eq "$(qos_mirror_ref minio/minio:RELEASE.2025 reg.local)" reg.local/minio/minio:RELEASE.2025
check "registre avec port"                 eq "$(qos_mirror_ref localhost:5000/a/b:1 reg.local)" reg.local/a/b:1
check "sans miroir, rien ne change"        eq "$(qos_mirror_ref qdrant/qdrant:v1.11.0 '')" qdrant/qdrant:v1.11.0
MANIFEST="$(printf '      containers:\n        - name: pg\n          image: postgres:17-alpine # commentaire\n      initContainers:\n        - image: busybox:1.37\n' | qos_mirror_images reg.local)"
check "réécrit les lignes image:"          contains "$MANIFEST" "image: reg.local/library/postgres:17-alpine # commentaire"
check "réécrit les images en liste"        contains "$MANIFEST" "- image: reg.local/library/busybox:1.37"
check "laisse le reste intact"             contains "$MANIFEST" "- name: pg"

# ---------------------------------------------------------------------------
echo "licence"
TENANT=0d6e7f80-91a2-4b3c-8d4e-5f6a7b8c9d0e
PAYLOAD="$(printf '{"version":1,"licenseId":"LIC-1","customer":"Hôpital Saint-Louis","tenantId":"%s","tier":"PRO"}' "$TENANT" \
  | base64 | tr -d '\n=' | tr '/+' '_-')"
printf '{\n  "format": "qualitos-license/1",\n  "payload": "%s",\n  "signature": "AAAA"\n}\n' "$PAYLOAD" > "$WORK/client.lic"
check "lit le client fixé par la licence"  eq "$(qos_license_tenant "$WORK/client.lic")" "$TENANT"
check "lit la raison sociale"              eq "$(qos_license_customer "$WORK/client.lic")" "Hôpital Saint-Louis"
printf 'pas une licence\n' > "$WORK/faux.lic"
check "refuse un fichier qui n'en est pas" bash -c ". '$ONPREM/lib.sh'; ! qos_license_tenant '$WORK/faux.lic'"

# ---------------------------------------------------------------------------
echo "valeurs du site"
SITE="$(QOS_HOST=q.acme.local QOS_REGISTRY=reg.local/qualitos QOS_TLS_MODE=secret bash "$ONPREM/site-values.sh")"
check "registre du site"                   contains "$SITE" 'imageRegistry: "reg.local/qualitos"'
check "émetteur des jetons sur l'hôte"     contains "$SITE" 'https://q.acme.local/auth/realms/qualitos'
check "Ollama du cluster par défaut"       contains "$SITE" 'OLLAMA_BASE_URL: "http://ollama:11434"'
check "seul l'hôte du modèle est autorisé" contains "$SITE" 'QOS_AI_ALLOWED_HOSTS: "ollama"'
check "aucune annotation snippet sans WAF" lacks "$SITE" "snippet:"
check "snippets désactivés par défaut"     contains "$SITE" "snippets: false"
check "snippets activés sur demande"       contains "$(QOS_HOST=h QOS_REGISTRY=r QOS_INGRESS_SNIPPETS=true bash "$ONPREM/site-values.sh")" "snippets: true"
check "pas d'émetteur en mode secret"      lacks "$SITE" "cluster-issuer"
SITE2="$(QOS_HOST=q.acme.local QOS_REGISTRY=r QOS_TLS_MODE=issuer QOS_CLUSTER_ISSUER=pki QOS_PULL_SECRET=acces \
  QOS_WAF=true QOS_OLLAMA_URL=https://ia.acme.local:11434 bash "$ONPREM/site-values.sh")"
check "émetteur de certificats du site"    contains "$SITE2" 'cert-manager.io/cluster-issuer: "pki"'
check "secret d'accès au registre"         contains "$SITE2" 'name: "acces"'
check "WAF et ses exclusions"              contains "$SITE2" "SecRuleRemoveById 911100"
check "le WAF suppose les snippets permis"  contains "$SITE2" "snippets: true"
check "Ollama du site"                     contains "$SITE2" 'QOS_AI_ALLOWED_HOSTS: "ia.acme.local"'
check "émetteur requis en mode issuer"     bash -c "! QOS_HOST=h QOS_REGISTRY=r QOS_TLS_MODE=issuer bash '$ONPREM/site-values.sh' >/dev/null 2>&1"
check "mode TLS inconnu refusé"            bash -c "! QOS_HOST=h QOS_REGISTRY=r QOS_TLS_MODE=auto bash '$ONPREM/site-values.sh' >/dev/null 2>&1"

# ---------------------------------------------------------------------------
echo "annuaire"
AVEC_GUILLEMET='a"b'
LDAP="$(QOS_LDAP_URL=ldaps://ad.acme.local QOS_LDAP_USERS_DN=OU=Staff,DC=acme QOS_LDAP_BIND_DN=CN=svc QOS_LDAP_BIND_PASSWORD="$AVEC_GUILLEMET" \
  REALM_ID=r1 "$PY" "$ONPREM/ldap-component.py" provider)"
check "fournisseur Active Directory"       contains "$LDAP" '"usernameLDAPAttribute": ["sAMAccountName"]'
check "annuaire en lecture seule"          contains "$LDAP" '"editMode": ["READ_ONLY"]'
check "valeur correctement échappée"       contains "$LDAP" '"bindCredential": ["a\"b"]'
LDAP2="$(QOS_LDAP_VENDOR=other QOS_LDAP_URL=ldap://x QOS_LDAP_USERS_DN=ou=p REALM_ID=r "$PY" "$ONPREM/ldap-component.py" provider)"
check "fournisseur OpenLDAP"               contains "$LDAP2" '"uuidLDAPAttribute": ["entryUUID"]'
check "liaison anonyme sans mot de passe"  lacks "$LDAP2" bindCredential
check "réglages manquants refusés"         bash -c "! QOS_LDAP_URL=ldap://x '$PY' '$ONPREM/ldap-component.py' provider >/dev/null 2>&1"
check "mappeur du client"                  contains "$(LDAP_ID=l TENANT_ID="$TENANT" "$PY" "$ONPREM/ldap-component.py" tenant)" "\"attribute.value\": [\"$TENANT\"]"
check "mappeur du rôle user"               contains "$(LDAP_ID=l "$PY" "$ONPREM/ldap-component.py" role)" '"role": ["user"]'

# ---------------------------------------------------------------------------
# Un faux kubectl : le cluster du banc. Sa conduite se règle par FAKE_*.
mkdir -p "$WORK/bin"
cat > "$WORK/bin/kubectl" <<'KUBECTL'
#!/usr/bin/env bash
case "$*" in
  "get nodes") exit "${FAKE_NODES:-0}" ;;
  "get nodes --no-headers") echo "noeud-1 Ready" ;;
  *"allocatable.memory"*) echo "${FAKE_MEM_KI:-33554432}Ki" ;;
  "get ingressclass"*) exit "${FAKE_INGRESS:-0}" ;;
  "get storageclass"*) exit "${FAKE_STORAGE:-0}" ;;
  *"get secret qualitos-realm-accounts"*) exit 1 ;;
  *"get secret"*) exit "${FAKE_SECRET:-0}" ;;
  *"create configmap"*) for a in "$@"; do case "$a" in --from-file=*) cp "${a#*=*=}" "$FAKE_OUT/realm.json" ;; esac; done ;;
  *"apply -f -"*) cat >> "$FAKE_OUT/applied.yaml" ;;
  *"get configmap"*) exit 1 ;;
  *"get pod"*) echo "" ;;
  *"create secret generic qualitos-license"*) echo "license-secret" >> "$FAKE_OUT/actions.txt"; echo "kind: Secret" ;;
  *"create secret"*) echo "kind: Secret" ;;
esac
exit 0
KUBECTL
printf '#!/usr/bin/env bash\nexec "%s" "$@"\n' "$PY" > "$WORK/bin/python3"
for t in openssl curl; do printf '#!/usr/bin/env bash\nexit 0\n' > "$WORK/bin/$t"; done
cat > "$WORK/bin/helm" <<'HELM'
#!/usr/bin/env bash
case "$1" in
  status) exit 1 ;;
  upgrade)
    echo "$*" > "$FAKE_OUT/helm-args.txt"
    prev=""
    for a in "$@"; do
      [ "$prev" = "--values" ] && cat "$a" >> "$FAKE_OUT/helm-values.yaml"
      prev="$a"
    done ;;
esac
exit 0
HELM
chmod +x "$WORK/bin/"*
export FAKE_OUT="$WORK"

echo "realm on-premise"
REALM_OUT="$(PATH="$WORK/bin:$PATH" PYTHONIOENCODING=utf-8 QOS_HOST=q.acme.local QOS_EDITION=onprem \
  QOS_TENANT_ID="$TENANT" QOS_ADMIN_EMAIL=dsi@acme.local bash "$ROOT/infra/k8s/deps/render-realm.sh" qualitos 2>&1)"
check "rendu sans erreur" test -f "$WORK/realm.json"
REALM_CHECK="$("$PY" - "$WORK/realm.json" "$TENANT" <<'PYCHK'
import io, json, sys
r = json.load(io.open(sys.argv[1], encoding="utf-8"))
humains = [u for u in r["users"] if not u.get("serviceAccountClientId")]
assert [u["username"] for u in humains] == ["admin"], humains
a = humains[0]
assert a["attributes"]["tenant_id"] == [sys.argv[2]]
assert a["realmRoles"] == ["admin_tenant"]
assert a["credentials"][0]["temporary"] is True
assert set(a["requiredActions"]) == {"CONFIGURE_TOTP", "UPDATE_PASSWORD"}
web = [c for c in r["clients"] if c["clientId"] == "qualitos-web"][0]
assert web["redirectUris"] == ["https://q.acme.local/*"]
print("ok")
PYCHK
)"
check "un seul administrateur, rattaché au client, mot de passe provisoire" eq "$REALM_CHECK" ok
check "aucun compte de démonstration annoncé" lacks "$REALM_OUT" "demo"
check "client requis en on-premise" bash -c "! PATH='$WORK/bin:$PATH' QOS_HOST=h QOS_EDITION=onprem bash '$ROOT/infra/k8s/deps/render-realm.sh' ns >/dev/null 2>&1"

# ---------------------------------------------------------------------------
echo "vérification des prérequis"
cp "$WORK/client.lic" "$WORK/licence.lic"
cat > "$WORK/ok.conf" <<CONF
QOS_HOST=localhost
QOS_NAMESPACE=qualitos
QOS_ADMIN_EMAIL=dsi@acme.local
QOS_LICENSE_FILE=./licence.lic
QOS_REGISTRY=reg.local/qualitos
QOS_TLS_MODE=secret
CONF
verifier() { PATH="$WORK/bin:$PATH" bash "$ONPREM/install.sh" verifier "$1" 2>&1; }
OUT="$(verifier "$WORK/ok.conf")"; RC=$?
check "site complet : prérequis réunis" eq "$RC" 0
check "le client de la licence est annoncé" contains "$OUT" "Hôpital Saint-Louis"
OUT="$(FAKE_INGRESS=1 FAKE_SECRET=1 verifier "$WORK/ok.conf")"; RC=$?
check "prérequis manquants : arrêt" eq "$RC" 1
check "dit quelle classe d'ingress manque" contains "$OUT" "classe d'ingress nginx absente"
check "dit comment poser le certificat" contains "$OUT" "create secret tls"
sed 's/^QOS_ADMIN_EMAIL=.*/QOS_ADMIN_EMAIL=pas-une-adresse/' "$WORK/ok.conf" > "$WORK/bad.conf"
OUT="$(verifier "$WORK/bad.conf")"; RC=$?
check "adresse e-mail invalide refusée" contains "$OUT" "n'est pas une adresse"
printf 'QOS_LDAP_URL=ad.acme.local\n' >> "$WORK/ok.conf"
OUT="$(verifier "$WORK/ok.conf")"
check "annuaire incomplet signalé" contains "$OUT" "QOS_LDAP_USERS_DN requis"
check "schéma d'annuaire refusé" contains "$OUT" "doit commencer par ldap://"

# ---------------------------------------------------------------------------
echo "déploiement on-premise de bout en bout (faux cluster)"
rm -f "$WORK/applied.yaml" "$WORK/helm-args.txt" "$WORK/helm-values.yaml" "$WORK/actions.txt" "$WORK/realm.json"
cat > "$WORK/deploy.conf" <<CONF
QOS_HOST=q.acme.local
QOS_NAMESPACE=client-qualite
QOS_ADMIN_EMAIL=dsi@acme.local
QOS_LICENSE_FILE=./licence.lic
QOS_REGISTRY=reg.acme.local/qualitos
QOS_MIRROR_REGISTRY=reg.acme.local/miroir
QOS_STORAGE_CLASS=ceph-rbd
QOS_TLS_MODE=secret
QOS_OLLAMA_MODEL=mistral:7b
QOS_BACKUP_S3_URL=https://s3.acme.local/sauvegardes/qualitos
QOS_BACKUP_S3_ACCESS_KEY=cle-acces
QOS_BACKUP_S3_SECRET_KEY=xxxx-xxxx-xxxx
CONF
DEPLOY_OUT="$(PATH="$WORK/bin:$PATH" PYTHONIOENCODING=utf-8 bash "$ROOT/infra/k8s/deploy.sh" onprem v1.2.3 "$WORK/deploy.conf" 2>&1)"; RC=$?
check "le déploiement va au bout" eq "$RC" 0
[ "$RC" = 0 ] || printf '%s\n' "$DEPLOY_OUT" | tail -15 >&2
APPLIED="$(cat "$WORK/applied.yaml" 2>/dev/null)"
check "namespace du site"                  contains "$APPLIED" "name: client-qualite"
check "images tierces depuis le miroir"    contains "$APPLIED" "image: reg.acme.local/miroir/library/postgres:17-alpine"
check "Keycloak depuis le miroir"          contains "$APPLIED" "image: reg.acme.local/miroir/keycloak/keycloak:"
check "aucune image publique restante"     lacks "$APPLIED" "image: postgres:"
check "classe de stockage du site"         contains "$APPLIED" "storageClassName: ceph-rbd"
check "plus de local-path"                 lacks "$APPLIED" "storageClassName: local-path"
check "Ollama dans le cluster"             contains "$APPLIED" "name: ollama-models"
check "modèle du site"                     contains "$APPLIED" "ollama pull 'mistral:7b'"
check "copie hors serveur programmée"      contains "$APPLIED" "name: backup-offsite"
check "pas l'Ollama de l'hôte SaaS"        lacks "$APPLIED" "10.42.0.1"
check "hôte de Keycloak"                   contains "$APPLIED" "https://q.acme.local/auth"
check "licence posée en secret"            contains "$(cat "$WORK/actions.txt" 2>/dev/null)" "license-secret"
check "realm on-premise rendu"             test -f "$WORK/realm.json"
HELM_ARGS="$(cat "$WORK/helm-args.txt" 2>/dev/null)"
check "release « qualitos » au tag demandé" contains "$HELM_ARGS" "upgrade --install qualitos "
check "tag sans le v"                      contains "$HELM_ARGS" "global.imageTag=1.2.3"
check "valeurs on-premise"                 contains "$HELM_ARGS" "values-onprem.yaml"
HELM_VALUES="$(cat "$WORK/helm-values.yaml" 2>/dev/null)"
check "valeurs du site transmises"         contains "$HELM_VALUES" 'imageRegistry: "reg.acme.local/qualitos"'
check "édition on-premise"                 contains "$HELM_VALUES" "QUALITOS_EDITION: onprem"
check "message final : où se connecter"    contains "$DEPLOY_OUT" "https://q.acme.local"
check "pas de promotion en production"     lacks "$DEPLOY_OUT" "Promotion en production"

# ---------------------------------------------------------------------------
echo "préproduction SaaS : rien ne change"
rm -f "$WORK/applied.yaml" "$WORK/helm-args.txt" "$WORK/helm-values.yaml" "$WORK/actions.txt"
SAAS_OUT="$(env -u QOS_STORAGE_CLASS -u QOS_MIRROR_REGISTRY PATH="$WORK/bin:$PATH" PYTHONIOENCODING=utf-8 \
  bash "$ROOT/infra/k8s/deploy.sh" preprod v1.2.3 2>&1)"; RC=$?
check "la préproduction se déploie"        eq "$RC" 0
APPLIED="$(cat "$WORK/applied.yaml" 2>/dev/null)"
check "images publiques, sans miroir"      contains "$APPLIED" "image: postgres:17-alpine"
check "stockage local-path"                contains "$APPLIED" "storageClassName: local-path"
check "Ollama de l'hôte"                   contains "$APPLIED" "10.42.0.1"
check "pas d'Ollama dans le cluster"       lacks "$APPLIED" "name: ollama-models"
check "pas de copie hors serveur sans destination" lacks "$APPLIED" "name: backup-offsite"
check "pas de licence"                     lacks "$(cat "$WORK/actions.txt" 2>/dev/null)" "license-secret"
HELM_ARGS="$(cat "$WORK/helm-args.txt" 2>/dev/null)"
check "release qualitos-preprod"           contains "$HELM_ARGS" "upgrade --install qualitos-preprod "
check "valeurs de préproduction seules"    contains "$HELM_ARGS" "values-preprod.yaml"
check "pas de valeurs on-premise"          lacks "$HELM_ARGS" "values-onprem"
check "promotion en production annoncée"   contains "$SAAS_OUT" "Promotion en production"

# ---------------------------------------------------------------------------
echo "mode léger : scripts repris des manifestes"
EXTRACT="$PY $ONPREM/compose/extract-script.py"
PG_INIT="$($EXTRACT "$ROOT/infra/k8s/deps/10-postgres.yaml" '^kind: ConfigMap' 'init\.sh: \|')"
check "init PostgreSQL extrait"            contains "$PG_INIT" "qualitos_nlq_ro"
check "init PostgreSQL : syntaxe"          bash -n <(printf '%s\n' "$PG_INIT")
MINIO_INIT="$($EXTRACT "$ROOT/infra/k8s/deps/50-minio.yaml" '^kind: Job' '^\s+- \|')"
check "init MinIO extrait"                 contains "$MINIO_INIT" "qualitos-evidence"
check "init MinIO : syntaxe"               bash -n <(printf '%s\n' "$MINIO_INIT")
BACKUP="$($EXTRACT "$ROOT/infra/k8s/deps/60-backup.yaml" '^kind: CronJob' '^\s+- \|')"
check "sauvegarde extraite"                contains "$BACKUP" "pg_dump"
check "manifeste sans le script : refus"   bash -c "! $EXTRACT '$ROOT/infra/k8s/deps/30-qdrant.yaml' '^kind: Job' 'rien' >/dev/null 2>&1"

# ---------------------------------------------------------------------------
echo "mode léger : installation à blanc (faux docker)"
mkdir -p "$WORK/cbin"
# Faux docker : journalise chaque appel, répond ce qu'un Keycloak sain répondrait.
cat > "$WORK/cbin/docker" <<'DOCKER'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$DOCKER_LOG"
args=" $* "
case "$args" in
  *" compose version --short "*) echo 2.29.7; exit 0 ;;
  *" compose version "*) echo "Docker Compose version v2.29.7"; exit 0 ;;
  " info "*) exit 0 ;;
  " ps --format "*) exit 0 ;;
  " inspect "*) echo healthy; exit 0 ;;
  *" ps --status running --services "*) [ -n "${FAKE_RUNNING:-}" ] && echo postgres; exit 0 ;;
  *" ps -q keycloak "*) echo cid-keycloak; exit 0 ;;
  *" -f - "*) cat >/dev/null; exit 0 ;;
  *" get clients/"*"/client-secret "*) echo "secret-${args#* get clients/}" | cut -d/ -f1; exit 0 ;;
  *" get clients "*"clientId=qualitos-web "*) echo id-web; exit 0 ;;
  *" get clients "*"clientId=api-quality-engine-ai "*) echo id-ai; exit 0 ;;
  *" get clients "*"clientId=qualitos-provisioner "*)
    [ -f "$DOCKER_LOG.prov" ] && echo id-prov; exit 0 ;;
  *" create clients "*"clientId=qualitos-provisioner "*) touch "$DOCKER_LOG.prov"; exit 0 ;;
  *" config --services "*) printf 'postgres\nkeycloak\napi-core\nweb\nbackup\nbackup-offsite\n'; exit 0 ;;
  *" exec -T backup sh /backup.sh une-fois "*) [ -z "${FAKE_BACKUP_FAIL:-}" ]; exit $? ;;
esac
exit 0
DOCKER
printf '#!/usr/bin/env bash\nexec "%s" "$@"\n' "$PY" > "$WORK/cbin/python3"
printf '#!/usr/bin/env bash\nexit 7\n' > "$WORK/cbin/curl"
# Fausse sonde de ports : aucune socket en écoute.
#
# POURQUOI. La vérification des prérequis demande si 80 et 443 sont libres, et
# elle le demandait à la VRAIE machine. Le banc déroule pourtant une
# installation à blanc contre un faux cluster : il n'a rien à demander au
# réseau du poste qui l'exécute. Le jour où un service du coureur d'intégration
# a pris le 443, le prérequis est tombé, l'installation a refusé d'aller plus
# loin — c'est son rôle — et TRENTE-TROIS bancs sont tombés en cascade, sur un
# dépôt que rien n'avait modifié de ce côté.
#
# L'en-tête seul, comme `ss` l'écrit quand rien n'écoute.
printf '#!/usr/bin/env bash\necho "State Recv-Q Send-Q Local Address:Port Peer Address:Port"\n' \
  > "$WORK/cbin/ss"
chmod +x "$WORK/cbin/"*
# Un vrai certificat pour l'hôte : la vérification des prérequis l'éprouve.
# Chemins relatifs : l'openssl natif d'un poste Windows ne lit pas /tmp.
(
  cd "$WORK" || exit 1
  MSYS_NO_PATHCONV=1 openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=q.acme.local" \
    -addext "subjectAltName=DNS:q.acme.local" -keyout tls.key -out tls.crt >/dev/null 2>&1
  MSYS_NO_PATHCONV=1 openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=autre.local" \
    -keyout autre.key -out autre.crt >/dev/null 2>&1
)
cat > "$WORK/leger.conf" <<CONF
QOS_HOST=q.acme.local
QOS_ADMIN_EMAIL=dsi@acme.local
QOS_LICENSE_FILE=./licence.lic
QOS_REGISTRY=reg.acme.local/qualitos
QOS_MIRROR_REGISTRY=reg.acme.local/miroir
QOS_TLS_CERT=./tls.crt
QOS_TLS_KEY=./tls.key
QOS_COMPOSE_DIR=$WORK/opt
CONF
leger() {
  DOCKER_LOG="$WORK/docker.log" PATH="$WORK/cbin:$PATH" PYTHONIOENCODING=utf-8 \
    bash "$ONPREM/compose/qualitos-compose.sh" "$@" 2>&1
}
OUT="$(leger verifier "$WORK/leger.conf")"; RC=$?
check "prérequis du mode léger réunis"     eq "$RC" 0
[ "$RC" = 0 ] || printf '%s\n' "$OUT" | tail -15 >&2
sed 's#^QOS_TLS_CERT=.*#QOS_TLS_CERT=./autre.crt#; s#^QOS_TLS_KEY=.*#QOS_TLS_KEY=./autre.key#' "$WORK/leger.conf" > "$WORK/leger-autre.conf"
OUT="$(leger verifier "$WORK/leger-autre.conf")"; RC=$?
check "certificat d'un autre hôte : arrêt" eq "$RC" 1
check "dit que le certificat ne couvre pas l'hôte" contains "$OUT" "ne couvre pas q.acme.local"
sed 's#^QOS_TLS_KEY=.*#QOS_TLS_KEY=./autre.key#' "$WORK/leger.conf" > "$WORK/leger-cle.conf"
OUT="$(leger verifier "$WORK/leger-cle.conf")"
check "clé d'un autre certificat refusée"  contains "$OUT" "ne correspond pas au certificat"

: > "$WORK/docker.log"
OUT="$(leger installer "$WORK/leger.conf" v1.2.3)"; RC=$?
check "l'installation va au bout"          eq "$RC" 0
[ "$RC" = 0 ] || printf '%s\n' "$OUT" | tail -20 >&2
ENVF="$(cat "$WORK/opt/.env" 2>/dev/null)"
check "version sans le v"                  contains "$ENVF" "QOS_VERSION=1.2.3"
check "images depuis le miroir"            contains "$ENVF" "QOS_IMG_POSTGRES=reg.acme.local/miroir/library/postgres:"
check "Keycloak depuis le miroir"          contains "$ENVF" "QOS_IMG_KEYCLOAK=reg.acme.local/miroir/keycloak/keycloak:"
check "IA dans le serveur"                 contains "$ENVF" "COMPOSE_PROFILES=ollama"
check "secret du client IA récupéré"       contains "$ENVF" "AI_CLIENT_SECRET=secret-id-ai"
check "compte de service créé puis lu"     contains "$ENVF" "KEYCLOAK_PROVISIONER_SECRET=secret-id-prov"
PG1="$(grep '^POSTGRES_PASSWORD=' "$WORK/opt/.env")"
check "mot de passe PostgreSQL généré"     test "${#PG1}" -ge 30
check "proxy à l'hôte du site"             contains "$(cat "$WORK/opt/proxy.conf" 2>/dev/null)" "server_name q.acme.local;"
check "plus de marqueur dans le proxy"     lacks "$(cat "$WORK/opt/proxy.conf" 2>/dev/null)" "__QOS_HOST__"
check "script de vidage : syntaxe"         sh -n "$WORK/opt/backup.sh"
check "vidage : même script que le CronJob" contains "$(cat "$WORK/opt/backup.sh" 2>/dev/null)" "sauvegarde vide pour"
check "licence posée"                      cmp -s "$WORK/licence.lic" "$WORK/opt/license/license.lic"
REALM="$(cat "$WORK/opt/realm/qualitos-realm.json" 2>/dev/null)"
check "realm : client de la licence"       contains "$REALM" "$TENANT"
check "realm : administrateur du site"     contains "$REALM" "dsi@acme.local"
check "realm : hôte du site"               contains "$REALM" "https://q.acme.local/*"
LOG="$(cat "$WORK/docker.log")"
check "Keycloak démarré avant l'application" bash -c "grep -n ' up -d postgres keycloak' '$WORK/docker.log' | head -1 | cut -d: -f1 > '$WORK/a'; grep -n ' up -d --remove-orphans' '$WORK/docker.log' | head -1 | cut -d: -f1 > '$WORK/b'; [ \"\$(cat '$WORK/a')\" -lt \"\$(cat '$WORK/b')\" ]"
check "anti-force-brute du realm master"   contains "$LOG" "update realms/master -s bruteForceProtected=true"
check "droits du compte de service"        contains "$LOG" "--rolename manage-users"
check "modèle d'IA téléchargé"             contains "$LOG" "ollama pull"
check "pas de vidage à la 1re installation" lacks "$LOG" "backup.sh une-fois"

: > "$WORK/docker.log"
OUT="$(FAKE_RUNNING=1 leger installer "$WORK/leger.conf" v1.2.4)"; RC=$?
check "mise à jour : va au bout"           eq "$RC" 0
check "mise à jour : secrets inchangés"    eq "$(grep '^POSTGRES_PASSWORD=' "$WORK/opt/.env")" "$PG1"
check "mise à jour : nouvelle version"     contains "$(cat "$WORK/opt/.env")" "QOS_VERSION=1.2.4"
check "mise à jour : une seule version"    eq "$(grep -c '^QOS_VERSION=' "$WORK/opt/.env")" 1
check "mise à jour : vidage de sûreté"     contains "$(cat "$WORK/docker.log")" "backup.sh une-fois"

printf 'QOS_OLLAMA_URL=http://ia.acme.local:11434\n' >> "$WORK/leger.conf"
OUT="$(leger installer "$WORK/leger.conf" v1.2.4)"
ENVF="$(cat "$WORK/opt/.env")"
check "IA du site : pas d'Ollama local"    contains "$ENVF" "COMPOSE_PROFILES="
check "IA du site : adresse"               contains "$ENVF" "QOS_OLLAMA_BASE_URL=http://ia.acme.local:11434"
check "IA du site : hôte autorisé"         contains "$ENVF" "QOS_OLLAMA_HOSTNAME=ia.acme.local"
check "IA du site : un seul profil"        eq "$(grep -c '^COMPOSE_PROFILES=' "$WORK/opt/.env")" 1

# ---------------------------------------------------------------------------
echo "paquet hors ligne"
check "image QualitOS vers le registre du site" eq "$(QOS_REGISTRY=reg.acme.local/qualitos qos_bundle_target app ghcr.io/couldevlop/qualitos/api-core:1.2.3)" reg.acme.local/qualitos/api-core:1.2.3
check "image tierce vers le miroir"          eq "$(QOS_MIRROR_REGISTRY=reg.acme.local/miroir qos_bundle_target tiers postgres:17-alpine)" reg.acme.local/miroir/library/postgres:17-alpine
# Signer en Ed25519 brut exige OpenSSL 3 (-rawin). Un poste plus ancien saute ces
# vérifications ; la CI, elle, les exige.
if openssl pkeyutl -help 2>&1 | grep -q -- '-rawin'; then
  B="$WORK/paquet"; mkdir -p "$B/images" "$B/models"
  (cd "$WORK" && openssl genpkey -algorithm ed25519 -out pk.key && openssl pkey -in pk.key -pubout -out pk.pub \
    && openssl genpkey -algorithm ed25519 -out autre-pk.key) >/dev/null 2>&1
  printf 'app ghcr.io/couldevlop/qualitos/api-core:1.2.3\ntiers postgres:17-alpine\n' > "$B/images.txt"
  printf 'image1' | gzip > "$B/images/001.tar.gz"; printf 'image2' | gzip > "$B/images/002.tar.gz"
  printf 'modeles' | gzip > "$B/models/ollama-models.tar.gz"
  echo 1.2.3 > "$B/VERSION"
  signer() {  # <paquet> <clé>
    (cd "$1" && find . -type f ! -name 'SHA256SUMS*' | sed 's#^\./##' | LC_ALL=C sort | while IFS= read -r f; do sha256sum "$f"; done > SHA256SUMS)
    (cd "$WORK" && openssl pkeyutl -sign -inkey "$(basename "$2")" -rawin -in "paquet/SHA256SUMS" | openssl base64 -A > "paquet/SHA256SUMS.sig")
  }
  signer "$B" "$WORK/pk.key"
  check "paquet intègre accepté"               qos_bundle_verify "$B" "$WORK/pk.pub"
  cp -r "$B" "$WORK/paquet-ok"
  printf 'tiers evil/image:1\n' >> "$B/images.txt"
  check "liste d'images altérée : refus"       bash -c ". '$ONPREM/lib.sh'; ! qos_bundle_verify '$B' '$WORK/pk.pub' 2>/dev/null"
  rm -rf "$B"; cp -r "$WORK/paquet-ok" "$B"; signer "$B" "$WORK/autre-pk.key"
  check "signé par une autre clé : refus"      bash -c ". '$ONPREM/lib.sh'; ! qos_bundle_verify '$B' '$WORK/pk.pub' 2>/dev/null"
  rm -rf "$B"; cp -r "$WORK/paquet-ok" "$B"; printf 'ajout' > "$B/models/ajout.tar.gz"
  check "fichier ajouté après signature : refus" bash -c ". '$ONPREM/lib.sh'; ! qos_bundle_verify '$B' '$WORK/pk.pub' 2>/dev/null"
  rm -rf "$B"; cp -r "$WORK/paquet-ok" "$B"; rm "$B/SHA256SUMS.sig"
  check "sans signature : refus"               bash -c ". '$ONPREM/lib.sh'; ! qos_bundle_verify '$B' '$WORK/pk.pub' 2>/dev/null"
  rm -rf "$B"; cp -r "$WORK/paquet-ok" "$B"
  printf '%s  ../../etc/passwd\n' "$(printf x | sha256sum | cut -d' ' -f1)" >> "$B/SHA256SUMS"
  (cd "$WORK" && openssl pkeyutl -sign -inkey pk.key -rawin -in paquet/SHA256SUMS | openssl base64 -A > paquet/SHA256SUMS.sig)
  check "chemin hors du paquet : refus"        bash -c ". '$ONPREM/lib.sh'; ! qos_bundle_verify '$B' '$WORK/pk.pub' 2>/dev/null"
  rm -rf "$B"; cp -r "$WORK/paquet-ok" "$B"
  : > "$WORK/docker.log"
  LOADED="$(DOCKER_LOG="$WORK/docker.log" PATH="$WORK/cbin:$PATH" QOS_REGISTRY=reg.acme.local/qualitos \
    QOS_MIRROR_REGISTRY=reg.acme.local/miroir bash -c ". '$ONPREM/lib.sh'; qos_bundle_load '$B' push")"
  LOG="$(cat "$WORK/docker.log")"
  check "images chargées"                      eq "$(grep -c '^load' "$WORK/docker.log")" 2
  check "renommées pour le site"               contains "$LOG" "tag ghcr.io/couldevlop/qualitos/api-core:1.2.3 reg.acme.local/qualitos/api-core:1.2.3"
  check "poussées vers le registre du site"    contains "$LOG" "push --quiet reg.acme.local/miroir/library/postgres:17-alpine"
  check "liste des images posées"              contains "$LOADED" "reg.acme.local/qualitos/api-core:1.2.3"
  # Le mode léger avec le paquet : rien n'est tiré d'Internet, modèles posés.
  # Une copie des scripts dont la clé épinglée est celle du banc : la vraie clé
  # de l'éditeur ne signe jamais rien ici.
  mkdir -p "$WORK/depot" && cp -r "$ROOT/infra" "$WORK/depot/" && cp "$WORK/pk.pub" "$WORK/depot/infra/onprem/bundle/editeur-paquet.pub"
  : > "$WORK/docker.log"
  OUT="$(QOS_BUNDLE="$B" DOCKER_LOG="$WORK/docker.log" PATH="$WORK/cbin:$PATH" PYTHONIOENCODING=utf-8     bash "$WORK/depot/infra/onprem/compose/qualitos-compose.sh" installer "$WORK/leger.conf" v1.2.3 2>&1)"; RC=$?
  check "mode léger hors ligne : va au bout"   eq "$RC" 0
  [ "$RC" = 0 ] || printf '%s\n' "$OUT" | tail -15 >&2
  LOG="$(cat "$WORK/docker.log")"
  check "hors ligne : aucun pull"              lacks "$LOG" " pull"
  check "hors ligne : images du paquet"        contains "$LOG" "load"
  OUT="$(QOS_BUNDLE="$B" leger verifier "$WORK/leger.conf")"
  check "paquet signé par une clé inconnue du dépôt : refus" contains "$OUT" "paquet hors ligne refusé"
else
  [ -z "${CI:-}" ] || { FAIL=$((FAIL + 1)); echo "  ÉCHEC OpenSSL 3 requis en CI pour le paquet hors ligne" >&2; }
  echo "  (signature Ed25519 : OpenSSL 3 absent de ce poste, vérifications sautées)"
fi

# ---------------------------------------------------------------------------
echo "copie hors serveur (mode léger)"
OFFSITE="$($EXTRACT "$ROOT/infra/k8s/deps/61-backup-offsite.yaml" '^kind: CronJob' '^\s+- \|')"
check "script de copie : syntaxe"            sh -n <(printf '%s\n' "$OFFSITE")
check "copie sans suppression distante"      lacks "$OFFSITE" "--remove"
check "destination en clair refusée"         contains "$OFFSITE" "non chiffrée"
sed '/^QOS_OLLAMA_URL=/d' "$WORK/leger.conf" > "$WORK/leger-s3.conf"
printf 'QOS_BACKUP_S3_URL=https://s3.acme.local/b/q\nQOS_BACKUP_S3_ACCESS_KEY=a\nQOS_BACKUP_S3_SECRET_KEY=xxxx-xxxx-xxxx\n' >> "$WORK/leger-s3.conf"
OUT="$(leger installer "$WORK/leger-s3.conf" v1.2.4)"; RC=$?
check "avec destination : va au bout"        eq "$RC" 0
check "profils IA et hors-site"              contains "$(cat "$WORK/opt/.env")" "COMPOSE_PROFILES=ollama,hors-site"
check "script de copie posé"                 sh -n "$WORK/opt/backup-offsite.sh"

# ---------------------------------------------------------------------------
echo "restauration d'un vidage (mode léger)"
BK="$WORK/opt/sauvegardes"
vidage() {  # vidage <jour> <taille de keycloak.dump>
  mkdir -p "$BK/$1"
  printf 'CREATE ROLE qualitos;\n' > "$BK/$1/globals.sql"
  for db in qualitos_core qualitos_quality qualitos_iot; do head -c 2048 /dev/zero > "$BK/$1/$db.dump"; done
  head -c "$2" /dev/zero > "$BK/$1/keycloak.dump"
}
vidage 2026-12-10 2048
vidage 2026-12-11 10
restaurer() { : > "$WORK/docker.log"; leger restaurer "$WORK/leger.conf" "$@" < /dev/null; }

OUT="$(restaurer)"; RC=$?
check "sans date : usage"                    eq "$RC" 2
OUT="$(restaurer 10/12/2026)"; RC=$?
check "date mal formée : refus"              eq "$RC" 2
check "date mal formée : dit le format"      contains "$OUT" "AAAA-MM-JJ"
OUT="$(restaurer 2026-12-09)"; RC=$?
check "jour sans vidage : refus"             eq "$RC" 1
check "jour sans vidage : le dit"            contains "$OUT" "aucun vidage du 2026-12-09"
OUT="$(QOS_CONFIRMER=oui restaurer 2026-12-11)"; RC=$?
check "vidage vide : refus"                  eq "$RC" 1
check "vidage vide : nomme la base"          contains "$OUT" "vidage vide pour keycloak"
check "vidage vide : rien n'est touché"      lacks "$(cat "$WORK/docker.log")" "dropdb"
OUT="$(restaurer 2026-12-10)"; RC=$?
check "sans confirmation : refus"            eq "$RC" 1
check "sans confirmation : rien n'est touché" eq "$(cat "$WORK/docker.log")" ""
OUT="$(QOS_CONFIRMER=oui FAKE_BACKUP_FAIL=1 restaurer 2026-12-10)"; RC=$?
check "vidage de sûreté en échec : arrêt"    eq "$RC" 1
check "vidage de sûreté en échec : bases intactes" lacks "$(cat "$WORK/docker.log")" "dropdb"
check "vidage de sûreté en échec : application non arrêtée" lacks "$(cat "$WORK/docker.log")" " stop "

OUT="$(QOS_CONFIRMER=oui restaurer 2026-12-10)"; RC=$?
check "restauration : va au bout"            eq "$RC" 0
[ "$RC" = 0 ] || printf '%s\n' "$OUT" | tail -15 >&2
LOG="$(cat "$WORK/docker.log")"
ligne() { grep -n -m1 -- "$1" "$WORK/docker.log" | cut -d: -f1; }
avant() { [ -n "$(ligne "$1")" ] && [ -n "$(ligne "$2")" ] && [ "$(ligne "$1")" -lt "$(ligne "$2")" ]; }
check "vidage de sûreté avant l'arrêt"       avant "backup.sh une-fois" " stop "
check "arrêt avant la restauration"          avant " stop " "pg_restore"
check "restauration avant le redémarrage"    avant "pg_restore" " up -d"
check "l'application est arrêtée"            contains "$(grep ' stop ' "$WORK/docker.log")" "keycloak api-core web"
check "la base et les sauvegardes restent"   lacks "$(grep ' stop ' "$WORK/docker.log")" "postgres"
check "les rôles avant les bases"            avant "globals.sql" "dropdb"
# La plus récente : un essai arrêté plus haut a pu laisser la sienne.
STAGE="$(find "$BK" -maxdepth 1 -type d -name 'restauration-*' | sort | tail -1)"
for db in qualitos_core qualitos_quality qualitos_iot keycloak; do
  check "$db recréée depuis le vidage mis à part" contains "$(grep pg_restore "$WORK/docker.log")" "/backups/$(basename "$STAGE")/$db.dump"
  check "$db effacée avant"                  contains "$LOG" "dropdb -h postgres -U qualitos --if-exists --force $db"
done
check "vidage restauré mis à part"           test -s "$STAGE/keycloak.dump"
check "pièces jointes annoncées non restaurées" contains "$OUT" "NON restaurées"

echo
echo "$PASS réussi(s), $FAIL échec(s)"
[ "$FAIL" -eq 0 ]
