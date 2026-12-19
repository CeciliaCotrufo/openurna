set -euo pipefail

CERT_DIR="$(cd "$(dirname "$0")/.." && pwd)/certs"
DAYS=365
COMPONENTS=(identity-server ballot-box-1 ballot-box-2 bulletin-board scrutineer-1 scrutineer-2 scrutineer-3)

mkdir -p "$CERT_DIR"
cd "$CERT_DIR"

# local certificate authority
if [[ ! -f ca.key ]]; then
  openssl ecparam -name prime256v1 -genkey -noout -out ca.key
  openssl req -x509 -new -key ca.key -sha256 -days "$DAYS" \
    -subj "/CN=OpenUrna Local CA" -out ca.crt \
    -addext "basicConstraints=critical,CA:TRUE" \
    -addext "keyUsage=critical,keyCertSign,cRLSign"
fi

# one key pair and one CA-signed certificate per component
for name in "${COMPONENTS[@]}"; do
  openssl ecparam -name prime256v1 -genkey -noout -out "$name.key"
  openssl req -new -key "$name.key" -subj "/CN=$name" -out "$name.csr"
  openssl x509 -req -in "$name.csr" -CA ca.crt -CAkey ca.key -CAcreateserial \
    -days "$DAYS" -sha256 -out "$name.crt" \
    -extfile <(printf '%s\n' \
      "basicConstraints=CA:FALSE" \
      "keyUsage=critical,digitalSignature" \
      "extendedKeyUsage=serverAuth,clientAuth" \
      "subjectAltName=DNS:$name,DNS:localhost")
  rm "$name.csr"
done

# readable by the non-root user inside the containers
chmod 644 ./*.key ./*.crt

echo "Certificates created in $CERT_DIR"
