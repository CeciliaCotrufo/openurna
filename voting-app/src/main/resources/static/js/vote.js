// Steps of the voting page: login, ballot request, choice, check, receipt.

import { BallotNotAvailable, castBallot } from "./ballot.js";
import { ballotGroups, readElection } from "./election.js";
import { IdentityServer } from "./identity.js";
import { TokenStore, obtainToken, savedToken } from "./token.js";

const byId = id => document.getElementById(id);
const { electionId, identityServer: address } = document.querySelector("main").dataset;
const identityServer = new IdentityServer(address, electionId);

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

function message(error) {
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
    const election = await readElection();
    byId("title").textContent = election.title;
    fillBallot(election);

    const student = await identityServer.currentStudent();
    if (!student) {
        show("login");
        return;
    }
    publicKey = await identityServer.tokenKey();
    store = new TokenStore(electionId, student.studentId);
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

function fillBallot(election) {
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

async function send() {
    const receipt = await castBallot(electionId, chosen.id, token);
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
