#!/usr/bin/env bash
set -euo pipefail

CERT_DIR="$(cd "$(dirname "$0")/.." && pwd)/certs"
DAYS=365
# the components that write on the bulletin board
WRITERS=(identity-server ballot-box-1 ballot-box-2 bulletin-board commission-panel scrutineer-1 scrutineer-2 scrutineer-3)
COMPONENTS=("${WRITERS[@]}" voting-app)

mkdir -p "$CERT_DIR"
cd "$CERT_DIR"

# Docker creates an empty folder in place of a file that it does not find
rmdir ./*.key ./*.crt 2>/dev/null || true

# local certificate authority
if [[ ! -f ca.key ]]; then
  openssl ecparam -name prime256v1 -genkey -noout -out ca.key
  openssl req -x509 -new -key ca.key -sha256 -days "$DAYS" \
    -subj "/CN=OpenUrna Local CA" -out ca.crt \
    -addext "basicConstraints=critical,CA:TRUE" \
    -addext "keyUsage=critical,keyCertSign,cRLSign"
fi

# issue <component> <file> [extension...]: a new key pair and its CA-signed certificate
issue() {
  local name=$1 file=$2
  shift 2
  openssl ecparam -name prime256v1 -genkey -noout -out "$file.key"
  openssl req -new -key "$file.key" -subj "/CN=$name" -out "$file.csr"
  openssl x509 -req -in "$file.csr" -CA ca.crt -CAkey ca.key -CAcreateserial \
    -days "$DAYS" -sha256 -out "$file.crt" \
    -extfile <(printf '%s\n' "basicConstraints=CA:FALSE" "keyUsage=critical,digitalSignature" "$@")
  rm "$file.csr"
}

# TLS keys
for name in "${COMPONENTS[@]}"; do
  issue "$name" "$name" "extendedKeyUsage=serverAuth,clientAuth" "subjectAltName=DNS:$name,DNS:localhost"
done

# signing keys, separate from the TLS ones. A valid one is never replaced, otherwise the
# signatures already on the board could not be checked any more
for name in "${WRITERS[@]}"; do
  if ! openssl verify -CAfile ca.crt "$name.sign.crt" >/dev/null 2>&1; then
    issue "$name" "$name.sign"
  fi
done

# readable by the non-root user inside the containers
chmod 644 ./*.key ./*.crt

# only public files, for the components that check the signatures
mkdir -p public
cp ca.crt ./*.sign.crt public/

echo "Certificates created in $CERT_DIR"
