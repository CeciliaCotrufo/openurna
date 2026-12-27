# OpenUrna

Voto elettronico per le elezioni studentesche. Il voto è cifrato nel browser, nessun server può collegarlo a chi ha votato, e chiunque può ricontrollare l'elezione dalla bacheca pubblica.

Progetto per il corso di Software Architecture and Pattern Design, Politecnico di Bari, A.A. 2026/2027, di Cecilia Cotrufo e Giuseppe Impagnatiello.

## Com'è fatto

| Modulo | Cosa fa | Indirizzo |
|---|---|---|
| `voting-app` | pagine per votare, cercare la ricevuta e vedere i risultati | http://localhost:8087 |
| `commission-panel` | pannello della commissione: configurazione, fasi e scrutinio | http://localhost:8088 |
| `identity-server` | login, diritto di voto e firma cieca della scheda | http://localhost:8081 |
| `ballot-box` | urna, due copie dietro HAProxy | http://localhost:8082 |
| `bulletin-board` | bacheca pubblica in sola aggiunta | http://localhost:8083 |
| `scrutineer-node` | un nodo per ogni scrutatore, con la sua quota della chiave | porte 8084, 8085 e 8086 |
| `verifier` | programma a riga di comando che ricontrolla l'elezione | |
| `openurna-core` | codice comune: crittografia, voci della bacheca, fasi e conteggio | |

Keycloak (http://localhost:8180) fa la parte del login di ateneo.

## Avvio

Servono Docker con Compose e Git. Per i test e il verifier servono anche Java 25 e Maven. Su Windows i comandi vanno scritti in Git Bash, dalla cartella del progetto.

**1. File `.env`.** Il ciclo mette una password casuale diversa in ogni riga:

```bash
cp .env.example .env
while grep -q change-me .env; do
  sed -i "0,/change-me/s//$(openssl rand -hex 32)/" .env
done
```

Per ora il TLS non è attivo, quindi bisogna anche dire alla bacheca di partire senza:

```bash
sed -i 's/BOARD_INSECURE=false/BOARD_INSECURE=true/' .env
```

**2. Certificati**, prima di avviare i container. Su Linux:

```bash
./scripts/generate-certs.sh
```

Su Windows:

```bash
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd):/work" -w /work alpine \
  sh -c "apk add --no-cache bash openssl && bash scripts/generate-certs.sh"
```

**3. Container.**

```bash
docker compose up -d --build
docker compose ps
```

I container sono 14. Per fermarli c'è `docker compose down`; con `-v` si cancellano anche tutti i dati.

## Utenti di prova

| Utente | Password | Chi è |
|---|---|---|
| `m.rossi` | `password` | studente del DEI, può votare |
| `l.bianchi` | `password` | studente del DEI, può votare |
| `p.verdi` | `password` | studente non attivo, non può votare |
| `g.neri` | `password` | studente del DMMM, non vota al DEI |
| `a.conti` | `password` | commissione elettorale, entra solo nel pannello |

Sono utenti finti, validi solo per il Keycloak locale.

## Provare un'elezione

1. Nel pannello, con `a.conti`, inserire la configurazione. L'identificativo deve essere `demo-2026` e il dipartimento `DEI`.
2. Creare la chiave. Quando i tre scrutatori hanno finito, pubblicare la configurazione e aprire il voto.
3. Nell'app votare con `m.rossi` e conservare la ricevuta. Per un secondo votante serve un'altra finestra in incognito.
4. Chiudere il voto dal pannello e cercare la ricevuta in http://localhost:8087/receipts. I voti arrivano sulla bacheca in ritardo e a gruppi, quindi con pochi voti compaiono solo dopo la chiusura.

Per un'altra elezione si aggiunge `ELECTION_ID=nuovo-nome` al `.env`, si riavvia con `docker compose up -d` e si usa quel nome nel pannello, dopo aver pubblicato i risultati di quella prima.

## Test

```bash
mvn clean install
node --test voting-app/src/test/js/encryption.test.mjs
```

Docker deve essere acceso, perché alcuni test usano un vero PostgreSQL.

## Verifier

Legge solo la bacheca e rifà tutti i controlli, compreso il conteggio:

```bash
mvn -q -pl verifier -am package -DskipTests
java -jar verifier/target/verifier-0.1.0-SNAPSHOT.jar --insecure http://localhost:8083
```

Con `--insecure` le firme non vengono controllate, quindi la verifica risulta sempre incompleta. Senza, si indica una cartella con `ca.crt` e i certificati di firma (`<nome>.sign.crt`):

```bash
java -jar verifier/target/verifier-0.1.0-SNAPSHOT.jar <indirizzo> certs
```

## Limiti

- Il TLS non è ancora attivo, e senza TLS la bacheca non controlla chi scrive.
- I nodi creano la chiave ma non fanno ancora lo scrutinio: l'elezione si ferma alla chiusura del voto.
- La stessa autorità locale emette tutti i certificati: va bene per le prove, non per un'elezione vera.
- Si può dare una sola preferenza, dentro la lista scelta.
