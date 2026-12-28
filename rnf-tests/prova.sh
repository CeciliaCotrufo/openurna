#!/usr/bin/env bash
# Tests of the measurable goals (RNF2-RNF6) on real containers, in a Docker project of their own.
# Use: bash rnf-tests/prova.sh <step>, from any folder. Without a step it lists them.
set -euo pipefail
export MSYS_NO_PATHCONV=1      # Git Bash must not change the paths inside the containers

cd "$(dirname "$0")/.."
WORK=rnf-tests/work
LOAD=${VOTI:-500}
MINUTES=${MINUTI:-10}
DOUBLES=100
FAILURE=120

# Every command goes through here: the project name keeps the data of the real election out of reach
dc() { docker compose -p openurna-rnf -f docker-compose.yml -f rnf-tests/compose.yml "$@"; }
tool() { dc run --rm -T rnf java -jar /app/rnf.jar "$@"; }
k6() { local name=$1; shift; dc run --rm -T k6 run --quiet --log-output="file=ricevute-$name.log" "$@" "/k6/$name.js"; }
board_sql() { dc exec -T bulletin-db psql -q -v ON_ERROR_STOP=1 -U bulletin -d bulletin "$@"; }
healthy() {
  for _ in $(seq 60); do
    dc run --rm -T k6 run --quiet /k6/pronte.js >/dev/null 2>&1 && return
    sleep 2
  done
  echo "Le urne non rispondono"; exit 1
}

avvia() {
  [ -f certs/public/ca.crt ] || { echo "Mancano i certificati: vedi il README"; exit 1; }
  if [ -n "$(dc ps -aq)" ]; then
    echo "L'ambiente di prova esiste già: prima 'bash rnf-tests/prova.sh pulisci'"; exit 1
  fi
  mkdir -p $WORK/risultati
  rm -f $WORK/*.log $WORK/*.json $WORK/risultati/*.txt
  dc build rnf
  dc up -d --build haproxy scrutineer-1 scrutineer-2 scrutineer-3 bulletin-board
  healthy
  tool prepara "$LOAD" $DOUBLES $FAILURE
  sleep 10                     # the ballot boxes read the phase every 5 seconds
  {
    date
    echo "Commit: $(git log --oneline -1 2>/dev/null || true)"
    docker info --format 'Docker {{.ServerVersion}}, {{.NCPU}} CPU, {{.MemTotal}} byte di memoria, {{.OperatingSystem}}'
  } | tee $WORK/risultati/ambiente.txt
}

carico() { k6 carico -e MINUTI="$MINUTES"; }

doppio() { k6 doppio; }

guasto() {
  k6 guasto &
  local load=$!
  sleep 20
  echo "Spengo di colpo ballot-box-1"
  dc kill ballot-box-1
  wait $load
  dc up -d --no-recreate ballot-box-1
  healthy
  echo "ballot-box-1 è di nuovo attiva"
}

manomissione() {
  local last n
  last=$(board_sql -tAc "SELECT max(sequence) FROM entry WHERE type = 'VOTE'" | tr -d '\r')
  [ -n "$last" ] || { echo "Nessun voto sulla bacheca: aspetta qualche minuto"; exit 1; }
  # the oldest vote: the nodes have already compared it, so it is the hardest case
  n=$(board_sql -tAc "SELECT sequence FROM entry WHERE type = 'VOTE' ORDER BY sequence LIMIT 1" | tr -d '\r')
  board_sql -c "CREATE TABLE IF NOT EXISTS originale AS SELECT * FROM entry WHERE false"
  {
    echo "Amministratore del database: modifico il voto della voce $n su $last"
    board_sql -c "INSERT INTO originale SELECT * FROM entry WHERE sequence = $n" \
      -c "ALTER TABLE entry DISABLE TRIGGER USER" \
      -c "UPDATE entry SET payload = payload || ' '::bytea WHERE sequence = $n"
    tool attendi-allarme
    board_sql -c "UPDATE entry SET payload = o.payload FROM originale o WHERE entry.sequence = o.sequence"
    tool attendi-accordo
    echo "Amministratore del database: cancello la voce $n"
    board_sql -c "DELETE FROM entry WHERE sequence = $n"
    tool attendi-allarme
    board_sql -c "INSERT INTO entry SELECT * FROM originale" -c "DROP TABLE originale" \
      -c "ALTER TABLE entry ENABLE TRIGGER USER"
    tool attendi-accordo
    echo "Voce rimessa a posto: i nodi sono di nuovo d'accordo"
  } | tee $WORK/risultati/manomissione.txt
}

fine() {
  tool chiudi
  {
    echo "Spengo scrutineer-3: lo scrutinio va avanti con 2 scrutatori su 3"
    dc kill scrutineer-3
    tool scrutinio
  } | tee $WORK/risultati/scrutinio.txt
  local start=$SECONDS
  dc run --rm -T rnf java -jar /app/verifier.jar https://bulletin-board:8083 /certs/public \
    | tee $WORK/risultati/verifier.txt
  echo "Tempo del verifier: $((SECONDS - start)) s" | tee -a $WORK/risultati/verifier.txt
}

pulisci() { dc --profile tools down -v; }

case "${1:-}" in
  avvia|carico|doppio|guasto|manomissione|fine|pulisci) "$1" ;;
  *) echo "Passi, in ordine: avvia, carico, doppio, guasto, manomissione, fine, pulisci" ;;
esac
