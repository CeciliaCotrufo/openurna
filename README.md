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
| `bulletin-board` | bacheca pubblica in sola aggiunta | https://localhost:8083 |
| `scrutineer-node` | un nodo per ogni scrutatore, con la sua quota della chiave e la sua copia della bacheca | https://localhost:8084, 8085 e 8086 |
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

**2. Certificati**, prima di avviare i container. Su Linux:

```bash
./scripts/generate-certs.sh
```

Su Windows:

```bash
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd):/work" -w /work alpine \
  sh -c "apk add --no-cache bash openssl && bash scripts/generate-certs.sh"
```

In `certs/public` finiscono i soli file pubblici: l'autorità e i certificati di firma. Rilanciando lo script le chiavi di firma restano le stesse.

**3. Container.**

```bash
docker compose up -d --build
docker compose ps
```

I container sono 14. Per fermarli c'è `docker compose down`; con `-v` si cancellano anche tutti i dati. Conviene cancellarli sempre tutti insieme: se si svuota solo la bacheca, i nodi la trovano diversa dalla loro copia e la segnalano come manomessa.

**4. Certificato nel browser.** La bacheca e i nodi usano HTTPS con certificati della nostra autorità, che il browser non conosce. Prima di aprire l'app bisogna andare una volta su https://localhost:8083/entries e scegliere "Avanzate" e poi "Procedi", altrimenti l'app dice che il server non risponde. Va rifatto in ogni finestra in incognito e dopo aver rigenerato i certificati.

## Chi può scrivere sulla bacheca

Tutti possono leggerla. Per scrivere serve il certificato TLS di un componente, e la voce deve essere firmata con la sua chiave di firma. Ognuno può scrivere solo le sue voci:

| Componente | Voci |
|---|---|
| `commission-panel` | configurazione, cambi di fase, risultati |
| `ballot-box-1` e `ballot-box-2` | voti e sigillo |
| `identity-server` | numero di gettoni rilasciati |
| `scrutineer-1`, `2` e `3` | la propria decifratura parziale |

Anche i nodi controllano il certificato di chi li chiama: solo il pannello avvia la creazione della chiave, solo la bacheca manda le voci nuove.

## Utenti di prova

| Utente | Password | Chi è |
|---|---|---|
| `m.rossi` | `password` | studente del DEI, può votare |
| `l.bianchi` | `password` | studente del DEI, può votare |
| `s.russo` | `password` | studente del DEI, può votare |
| `d.greco` | `password` | studente del DEI, può votare |
| `e.ferrara` | `password` | studente del DEI, può votare |
| `a.marino` | `password` | studente del DEI, può votare |
| `c.gallo` | `password` | studente del DEI, può votare |
| `f.costa` | `password` | studente del DEI, può votare |
| `v.leone` | `password` | studente del DEI, può votare |
| `n.fontana` | `password` | studente del DEI, può votare |
| `p.verdi` | `password` | studente non attivo, non può votare |
| `g.neri` | `password` | studente del DMMM, non vota al DEI |
| `a.conti` | `password` | commissione elettorale, entra solo nel pannello |

Sono utenti finti, validi solo per il Keycloak locale.

Gli scrutatori non passano da Keycloak: ognuno conferma dalla pagina del suo nodo, con la `SCRUTINEER_1_PASSWORD`, `SCRUTINEER_2_PASSWORD` o `SCRUTINEER_3_PASSWORD` del `.env`.

## Provare un'elezione

1. Nel pannello, con `a.conti`, inserire la configurazione. L'identificativo deve essere `demo-2026` e il dipartimento `DEI`.
2. Creare la chiave. Quando i tre scrutatori hanno finito, pubblicare la configurazione e aprire il voto.
3. Nell'app votare con `m.rossi` e conservare la ricevuta. Per un secondo votante serve una finestra in incognito, dove va accettato di nuovo il certificato della bacheca.
4. Chiudere il voto dal pannello e cercare la ricevuta in http://localhost:8087/receipts. I voti arrivano sulla bacheca in ritardo e a gruppi, quindi con pochi voti compaiono solo dopo la chiusura.
5. Quando i tre scrutatori hanno confermato la bacheca, avviare lo scrutinio dal pannello.
6. Aprire le pagine di almeno due nodi, per esempio https://localhost:8084 e https://localhost:8085, accettare il certificato e confermare con la password dello scrutatore. Ogni nodo ricontrolla i voti e decifra solo i totali.
7. Dal pannello contare i voti e pubblicare i risultati, che compaiono anche nell'app.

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
java -jar verifier/target/verifier-0.1.0-SNAPSHOT.jar https://localhost:8083 certs/public
```

La cartella contiene `ca.crt`, che serve anche per riconoscere la bacheca, e i certificati di firma. Se tutto è corretto l'ultima riga è "Verifica riuscita". L'opzione `--insecure` serve solo per una bacheca avviata senza certificati: le firme non vengono controllate e la verifica risulta incompleta.

## Limiti

- HTTPS è attivo sulla bacheca e sui nodi. Le pagine per gli studenti e la commissione, il server d'identità, l'urna e Keycloak sono ancora in HTTP: va bene sul proprio computer, non in rete.
- La stessa autorità locale emette tutti i certificati: va bene per le prove, non per un'elezione vera.
- Si può dare una sola preferenza, dentro la lista scelta.
