// Page of the scrutineer: shows the state of this node and asks for the confirmation of the tally.

const REFRESH_MILLIS = 5000;

const PHASES = {
    CONFIGURING: "Configurazione",
    OPEN: "Voto aperto",
    CLOSED: "Voto chiuso",
    TALLYING: "Scrutinio",
    PUBLISHED: "Risultati pubblicati",
};

const DECRYPTIONS = {
    NOT_READY: "Lo scrutinio non è ancora iniziato",
    WAITING_CONFIRMATION: "In attesa della tua conferma",
    PUBLISHED: "Pubblicata sulla bacheca",
};

const element = (id) => document.getElementById(id);

let electionId = null;
let wrongPassword = false;

function showProblem(text) {
    element("problem").textContent = text ?? "";
    element("problem").hidden = !text;
}

function showCopy(replica) {
    const problems = Object.entries(replica.problems);
    element("entries").textContent = replica.entries;
    element("last-check").textContent = replica.lastCheck
        ? new Date(replica.lastCheck).toLocaleString("it-IT") : "non ancora fatto";
    element("copy-result").textContent = problems.length === 0
        ? "Uguale alla bacheca e agli altri nodi" : "Ci sono differenze";
    element("copy-problems").replaceChildren(...problems.map(([who, what]) => {
        const item = document.createElement("li");
        item.textContent = `${who}: ${what}`;
        return item;
    }));
    element("copy-problems").hidden = problems.length === 0;
}

function show(node) {
    electionId = node.electionId;
    element("scrutineer").textContent = node.scrutineer;
    element("title").textContent = node.title ?? "Nessuna elezione sulla bacheca";
    showCopy(node.replica);

    element("election").hidden = electionId === null;
    element("phase").textContent = PHASES[node.phase] ?? "";
    element("seal-hash").textContent = node.sealHash ?? "l'urna non è ancora chiusa";
    element("decryption").textContent = node.working ? "Controllo dei voti in corso…" : DECRYPTIONS[node.decryption];
    element("confirmation").hidden = node.working || node.decryption !== "WAITING_CONFIRMATION";
}

async function refresh() {
    try {
        const response = await fetch("overview");
        if (!response.ok) {
            throw new Error(`status ${response.status}`);
        }
        const node = await response.json();
        show(node);
        showProblem(wrongPassword ? "Password sbagliata." : node.problem);
    } catch {
        showProblem("Il nodo non risponde.");
    }
}

async function confirmTally(event) {
    event.preventDefault();
    const button = event.target.querySelector("button");
    button.disabled = true;
    try {
        const response = await fetch(`decryption/${encodeURIComponent(electionId)}/confirmation`, {
            method: "POST",
            headers: {"Content-Type": "application/json"},
            body: JSON.stringify({password: element("password").value}),
        });
        element("password").value = "";
        wrongPassword = response.status === 403;
        await refresh();
    } catch {
        showProblem("Il nodo non risponde.");
    } finally {
        button.disabled = false;
    }
}

element("confirmation").addEventListener("submit", confirmTally);
await refresh();
setInterval(refresh, REFRESH_MILLIS);
