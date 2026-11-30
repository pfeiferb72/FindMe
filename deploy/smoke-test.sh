#!/usr/bin/env bash
# Rauchtest gegen ein laufendes Demosystem (docker compose up -d --build, Profil "demo").
# Prüft Nginx, Backend, Spring Session, PostgreSQL, Object Storage und die Kernabläufe.
#   BASE=http://localhost:8088 deploy/smoke-test.sh
set -euo pipefail

BASE="${BASE:-http://localhost:8088}"
OWNER_JAR=$(mktemp)
FINDER_JAR=$(mktemp)
ADMIN_JAR=$(mktemp)
trap 'rm -f "$OWNER_JAR" "$FINDER_JAR" "$ADMIN_JAR"' EXIT

step() { printf '\n==> %s\n' "$*"; }
fail() { echo "FEHLER: $*" >&2; exit 1; }
xsrf() { awk '$6=="XSRF-TOKEN"{print $7}' "$1" | tail -1; }
json() { python3 -c "import sys,json; d=json.load(sys.stdin); print(eval(sys.argv[1]))" "$1"; }
post() { # post JAR PFAD JSON
  curl -fsS -c "$1" -b "$1" -H "X-XSRF-TOKEN: $(xsrf "$1")" -H 'Content-Type: application/json' -d "$3" "$BASE$2"
}

step "Warte auf das System ($BASE)"
for i in $(seq 1 60); do
  if curl -fsS "$BASE/api/public/config" >/dev/null 2>&1; then break; fi
  [ "$i" -eq 60 ] && fail "System nicht erreichbar"
  sleep 5
done

step "Statische Auslieferung (Finder/Portal und Administration)"
curl -fsS "$BASE/" | grep -q '<div id="root">' || fail "index.html fehlt"
curl -fsS "$BASE/admin/" | grep -q 'ContactMe Administration' || fail "admin.html fehlt"
curl -fsSI "$BASE/" | grep -qi 'content-security-policy' || fail "CSP-Header fehlt"

step "Anmeldung Demo-Eigentümer"
curl -fsS -c "$OWNER_JAR" -b "$OWNER_JAR" "$BASE/api/public/config" >/dev/null
post "$OWNER_JAR" /api/auth/login '{"email":"demo@findme.example","password":"FindMe-Demo-2026!"}' | grep -q '"authenticated":true' \
  || fail "Anmeldung fehlgeschlagen"
ITEMS=$(curl -fsS -b "$OWNER_JAR" "$BASE/api/items")
ITEM_ID=$(echo "$ITEMS" | json 'next(i["id"] for i in d if i["name"]=="MacBook")')
QR_ID=$(echo "$ITEMS" | json 'next(i["qrCodes"][0]["id"] for i in d if i["name"]=="MacBook")')
QR_TOKEN=$(echo "$ITEMS" | json 'next(i["qrCodes"][0]["token"] for i in d if i["name"]=="MacBook")')
echo "Gegenstand $ITEM_ID, QR $QR_ID ($QR_TOKEN)"

step "Etikett als PDF und Foto-Upload (Object Storage)"
curl -fsS -b "$OWNER_JAR" -o /tmp/findme-label.pdf "$BASE/api/qr/$QR_ID/pdf?size=MEDIUM"
head -c 4 /tmp/findme-label.pdf | grep -q '%PDF' || fail "kein PDF"
python3 - <<'PY'
import struct, zlib
w, h = 16, 12
raw = b''.join(b'\x00' + b'\x33\x66\x99' * w for _ in range(h))
def chunk(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b'')
open('/tmp/findme-test.png', 'wb').write(png)
PY
curl -fsS -b "$OWNER_JAR" -c "$OWNER_JAR" -H "X-XSRF-TOKEN: $(xsrf "$OWNER_JAR")" -F "file=@/tmp/findme-test.png;type=image/png" \
  "$BASE/api/items/$ITEM_ID/photo" | grep -q '"hasPhoto":true' || fail "Foto-Upload fehlgeschlagen"
curl -fsS -b "$OWNER_JAR" -o /dev/null "$BASE/api/items/$ITEM_ID/photo"

step "Finder scannt den Code und schreibt ohne Registrierung"
curl -fsS -c "$FINDER_JAR" -b "$FINDER_JAR" "$BASE/api/public/f/$QR_TOKEN" | grep -q '"state":"ACTIVE"' || fail "Finder-Seite"
CHALLENGE=$(curl -fsS -c "$FINDER_JAR" -b "$FINDER_JAR" "$BASE/api/public/challenge" | json 'd["challenge"]')
NONCE=$(python3 - "$CHALLENGE" <<'PY'
import hashlib, sys
c = sys.argv[1]; d = int(c.split('.')[1]); n = 0
while True:
    h = hashlib.sha256(f"{c}:{n}".encode()).digest()
    bits = 0
    for b in h:
        if b == 0: bits += 8; continue
        bits += 8 - b.bit_length(); break
    if bits >= d: print(n); break
    n += 1
PY
)
CONTACT=$(post "$FINDER_JAR" "/api/public/f/$QR_TOKEN/contact" \
  "{\"message\":\"Rauchtest: MacBook gefunden\",\"foundLocation\":\"Bahnhof\",\"language\":\"de\",\"powChallenge\":\"$CHALLENGE\",\"powNonce\":\"$NONCE\"}")
PUBLIC_ID=$(echo "$CONTACT" | json 'd["conversationId"]')
curl -fsS -b "$FINDER_JAR" "$BASE/api/public/conversations/$PUBLIC_ID" | grep -q 'Rauchtest' || fail "Finder-Wiederaufruf per Cookie"
# Ein anderer Browser ohne Token sieht nichts
code=$(curl -s -o /dev/null -w '%{http_code}' "$BASE/api/public/conversations/$PUBLIC_ID")
[ "$code" = "403" ] || fail "Fremder Zugriff nicht verweigert ($code)"

step "Eigentümer antwortet"
CONV_ID=$(curl -fsS -b "$OWNER_JAR" "$BASE/api/conversations" | json "next(c['id'] for c in d if c['publicId']=='$PUBLIC_ID')")
post "$OWNER_JAR" "/api/conversations/$CONV_ID/messages" '{"body":"Danke! Rauchtest-Antwort"}' >/dev/null
curl -fsS -b "$FINDER_JAR" "$BASE/api/public/conversations/$PUBLIC_ID/messages" | grep -q 'Rauchtest-Antwort' || fail "Antwort nicht beim Finder"

step "Administration mit Zwei-Faktor-Anmeldung"
curl -fsS -c "$ADMIN_JAR" -b "$ADMIN_JAR" "$BASE/api/public/config" >/dev/null
post "$ADMIN_JAR" /api/auth/login '{"email":"admin@findme.example","password":"FindMe-Demo-2026!"}' | grep -q '"mfaRequired":true' \
  || fail "2FA nicht verlangt"
TOTP=$(python3 - <<'PY'
import base64, hashlib, hmac, struct, time
key = base64.b32decode('JBSWY3DPEHPK3PXP')
h = hmac.new(key, struct.pack('>Q', int(time.time()) // 30), hashlib.sha1).digest()
o = h[-1] & 15
print('%06d' % ((struct.unpack('>I', h[o:o+4])[0] & 0x7fffffff) % 1000000))
PY
)
post "$ADMIN_JAR" /api/auth/login/2fa "{\"code\":\"$TOTP\"}" | grep -q '"mfaVerified":true' || fail "2FA-Anmeldung fehlgeschlagen"
curl -fsS -b "$ADMIN_JAR" "$BASE/api/admin/statistics" | grep -q '"users"' || fail "Admin-Statistik"
code=$(curl -s -o /dev/null -w '%{http_code}' -b "$OWNER_JAR" "$BASE/api/admin/statistics")
[ "$code" = "403" ] || fail "Eigentümer erreicht Administration ($code)"

step "OpenAPI-Dokumentation"
curl -fsS "$BASE/api/docs" | grep -q '"openapi"' || fail "OpenAPI fehlt"

echo
echo "Rauchtest erfolgreich."
