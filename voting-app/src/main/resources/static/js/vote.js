// Steps of the voting page: login, ballot request, choice, check, receipt. Before the
// opening and after the closing the page only shows the state of the election.

import { BallotNotAvailable, castBallot } from "./ballot.js";
import { BulletinBoard } from "./board.js";
import { ballotGroups, readElection, readResult, resultRows } from "./election.js";
import { IdentityServer } from "./identity.js";
import { TokenStore, obtainToken, savedToken } from "./token.js";

const byId = id => document.getElementById(id);
const addresses = document.querySelector("main").dataset;
const board = new BulletinBoard(addresses.bulletinBoard);

let election;
let identityServer;
let store;
let publicKey;
let token;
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
    if (error instanceof BallotNotAvailable) {
        return "L'invio del voto non è ancora disponibile. La tua scheda resta in questo browser.";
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
    const student = await identityServer.currentStudent();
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
    token = savedToken(store, publicKey);
    if (token) {
        show("ballot");
    } else {
        show(await identityServer.isEligible() ? "request" : "not-eligible");
    }
}

async function requestToken() {
    try {
        token = await obtainToken(identityServer, store, publicKey);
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
    const receipt = await castBallot(election, chosen.id, token);
    // The token is spent: from now on nothing in this browser links the student to the ballot
    store.clear();
    byId("receipt-hash").textContent = receipt;
    show("receipt");
}

const requestButton = document.querySelector("#request button");
requestButton.addEventListener("click", () => run(requestToken, requestButton));
document.querySelector("#ballot form").addEventListener("submit", event => {
    event.preventDefault();
    byId("choice").textContent = chosen.choice;
    show("review");
});
byId("change").addEventListener("click", () => show("ballot"));
byId("send").addEventListener("click", () => run(send, byId("send")));

run(start);
