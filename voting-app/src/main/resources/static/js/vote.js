// Steps of the voting page: login, ballot request, choice, check, receipt. Before the
// opening and after the closing the page only shows the state of the election.

import { BallotBox, BallotRefused, WrongReceipt, castBallot, hasPendingBallot } from "./ballot.js";
import { BulletinBoard } from "./board.js";
import { ballotGroups, readElection, readResult, resultRows } from "./election.js";
import { EncryptionNotAvailable } from "./encryption.js";
import { IdentityServer, NotAStudent } from "./identity.js";
import { searchReceipt } from "./receipt-search.js";
import { TokenStore, obtainToken, savedToken } from "./token.js";

const byId = id => document.getElementById(id);
const addresses = document.querySelector("main").dataset;
const board = new BulletinBoard(addresses.bulletinBoard);
const ballotBox = new BallotBox(addresses.ballotBox);

let election;
let identityServer;
let store;
let publicKey;
let chosen;

function show(id) {
    for (const section of document.querySelectorAll("section")) {
        section.hidden = section.id !== id;
    }
    byId(id).querySelector("h2").focus();
}

/** Runs one step: the button stays disabled meanwhile and an error becomes a message. */
async function run(step, button) {
    byId("problem").hidden = true;
    if (button) {
        button.disabled = true;
    }
    try {
        await step();
    } catch (error) {
        console.error(error);
        byId("problem").textContent = message(error);
        byId("problem").hidden = false;
    } finally {
        if (button) {
            button.disabled = false;
        }
    }
}

class WrongTokenKey extends Error {
}

function message(error) {
    if (error instanceof WrongTokenKey) {
        return "Il server che rilascia le schede non usa la chiave pubblicata sulla bacheca. "
            + "Non richiedere la scheda e avvisa la commissione elettorale.";
    }
    if (error instanceof WrongReceipt) {
        return "La ricevuta dell'urna non corrisponde al tuo voto. Avvisa la commissione elettorale.";
    }
    if (error instanceof BallotRefused) {
        return refusal(error);
    }
    if (error instanceof EncryptionNotAvailable) {
        return "La chiave dell'elezione manca o non è valida: il voto non è stato inviato e non perdi la scheda. "
            + "Avvisa la commissione elettorale.";
    }
    if (error.status === 401) {
        return "La sessione è scaduta: ricarica la pagina e accedi di nuovo.";
    }
    if (error.status === 403) {
        return "Il voto non è aperto in questo momento.";
    }
    if (error instanceof TypeError) {
        return "Il server non risponde. Riprova tra poco: non perdi la scheda.";
    }
    return "Qualcosa non ha funzionato. Riprova: non perdi la scheda.";
}

function refusal({ reason, receiptHash }) {
    switch (reason) {
        case "TOKEN_ALREADY_USED":
            return "Con questa scheda è già stato inviato un altro voto: non puoi votare di nuovo.";
        case "ELECTION_NOT_OPEN":
            return "L'urna dice che il voto non è aperto. Se è appena iniziato, riprova tra qualche secondo. Se è "
                + `finito e avevi già provato a inviare, cerca questa ricevuta sulla bacheca: ${receiptHash}`;
        case "MALFORMED_BALLOT":
            return "L'urna non ha potuto leggere il voto. Scegli e invia di nuovo: non perdi la scheda.";
        default:
            return "L'urna non riconosce la tua scheda. Avvisa la commissione elettorale.";
    }
}

async function start() {
    election = await readElection(board);
    if (!election) {
        show("waiting");
        return;
    }
    byId("title").textContent = election.title;
    switch (election.phase) {
        case "CONFIGURING":
            byId("opening").textContent = `Apertura prevista: ${dateAndTime(election.opensAt)}.`;
            show("waiting");
            break;
        case "OPEN":
            await startVoting();
            break;
        case "PUBLISHED":
            fillResults(await readResult(board, election));
            show("results");
            break;
        default:
            show("closed");
    }
}

function dateAndTime(text) {
    return new Date(text).toLocaleString("it-IT", { dateStyle: "long", timeStyle: "short" });
}

async function startVoting() {
    fillBallot();
    identityServer = new IdentityServer(addresses.identityServer, election.electionId);
    let student;
    try {
        student = await identityServer.currentStudent();
    } catch (error) {
        if (error instanceof NotAStudent) {
            show("not-a-student");
            return;
        }
        throw error;
    }
    if (!student) {
        show("login");
        return;
    }
    publicKey = await identityServer.tokenKey();
    // With a key made only for this student, the server could recognize the ballot (RNF1)
    if (publicKey !== election.tokenKey) {
        throw new WrongTokenKey();
    }
    store = new TokenStore(election.electionId, student.studentId);
    if (hasPendingBallot(store, election)) {
        show("pending");
    } else if (savedToken(store, publicKey)) {
        show("ballot");
    } else {
        show(await identityServer.isEligible() ? "request" : "not-eligible");
    }
}

async function requestToken() {
    try {
        await obtainToken(identityServer, store, publicKey);
        show("ballot");
    } catch (error) {
        if (error.status !== 409) {
            throw error;
        }
        store.clear();
        show("already-issued");
    }
}

function fillBallot() {
    byId("options").replaceChildren(...ballotGroups(election).map(group => {
        const fieldset = document.createElement("fieldset");
        const legend = document.createElement("legend");
        legend.textContent = group.name;
        fieldset.append(legend, ...group.options.map(option => {
            const label = document.createElement("label");
            const input = document.createElement("input");
            input.type = "radio";
            input.name = "option";
            input.required = true;
            input.addEventListener("change", () => chosen = option);
            label.append(input, option.label);
            return label;
        }));
        return fieldset;
    }));
}

function fillResults(result) {
    byId("result-rows").replaceChildren(...resultRows(election, result).map(row => {
        const line = document.createElement("tr");
        line.className = row.isList ? "" : "candidate";
        const cells = [row.elected ? `${row.name} (eletto)` : row.name, row.votes, row.seats ?? ""];
        line.append(...cells.map(content => {
            const cell = document.createElement("td");
            cell.textContent = content;
            return cell;
        }));
        return line;
    }));
}

async function send() {
    try {
        byId("receipt-hash").textContent = await castBallot(ballotBox, store, election, chosen?.id);
        show("receipt");
    } catch (error) {
        if (hasPendingBallot(store, election)) {
            show("pending");
        } else if (error.reason === "MALFORMED_BALLOT") {
            show("ballot");
        } else if (error.reason === "TOKEN_ALREADY_USED") {
            show("already-issued");
        }
        throw error;
    }
}

async function logout() {
    location.assign(await identityServer.logout());
}

byId("logout").addEventListener("click", () => run(logout, byId("logout")));
const requestButton = document.querySelector("#request button");
requestButton.addEventListener("click", () => run(requestToken, requestButton));
document.querySelector("#ballot form").addEventListener("submit", event => {
    event.preventDefault();
    byId("choice").textContent = chosen.choice;
    show("review");
});
byId("check").addEventListener("click", () => run(
    () => searchReceipt(board, byId("receipt-hash").textContent, byId("check-answer")), byId("check")));
byId("change").addEventListener("click", () => show("ballot"));
for (const button of [byId("send"), byId("resend")]) {
    button.addEventListener("click", () => run(send, button));
}

run(start);
