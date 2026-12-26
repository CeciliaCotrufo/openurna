// Encryption and sending of the ballot (RF5).

import { optionIds } from "./election.js";
import { encryptBallot } from "./encryption.js";

/** The ballot box did not accept the ballot. The reasons are those of RejectionReason. */
export class BallotRefused extends Error {
    constructor(reason, receiptHash) {
        super(`Ballot refused: ${reason}`);
        this.reason = reason;
        this.receiptHash = receiptHash;
    }
}

/** The receipt is not the one of the ballot that was sent, or its signature is wrong. */
export class WrongReceipt extends Error {
}

export class BallotBox {

    constructor(address) {
        this.address = address;
    }

    /** Sends the ballot without cookies: the session of the identity server must not arrive here. */
    async send(ballot, token) {
        const response = await fetch(`${this.address}/ballots`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            credentials: "omit",
            body: JSON.stringify({ ballot, token })
        });
        const answer = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw answer.reason ? new BallotRefused(answer.reason) : new Error(`The ballot box answered ${response.status}`);
        }
        return answer;
    }
}

/** True if a ballot was already encrypted and sent, but no answer arrived. */
export function hasPendingBallot(store, election) {
    return Boolean(store.read(election.tokenKey)?.ballot);
}

/**
 * Encrypts the choice and sends it with the token. The encrypted ballot is saved before
 * sending it: if the answer is lost, calling this again sends the same one, which is
 * counted once. From then on the choice cannot change, so optionId is ignored.
 *
 * @returns hash of the encrypted ballot, that is the receipt
 */
export async function castBallot(ballotBox, store, election, optionId) {
    // One tab at a time: the token is valid for one ballot only
    return navigator.locks.request(store.name, async () => {
        const saved = store.read(election.tokenKey);
        if (!saved) {
            throw new BallotRefused("TOKEN_ALREADY_USED");
        }
        const pending = saved.ballot ? saved : await encrypt(store, saved, election, optionId);
        const receipt = await send(ballotBox, store, pending);
        if (receipt.electionId !== election.electionId || receipt.ballotHash !== pending.receiptHash) {
            throw new WrongReceipt("The receipt belongs to another ballot");
        }
        // Without the keys in CONFIG, only in the local tests, the receipts are not signed
        if (election.ballotBoxes && !await isSigned(receipt, election.ballotBoxes)) {
            throw new WrongReceipt("The signature of the receipt is not valid");
        }
        // The token is spent: from now on nothing in this browser links the student to the ballot
        store.clear();
        return receipt.ballotHash;
    });
}

/** Checks the signature with the key that the commission published for that ballot box. */
async function isSigned({ electionId, ballotHash, signer, signature }, ballotBoxes) {
    const ballotBox = ballotBoxes.find(({ name }) => name === signer);
    if (!ballotBox || !signature) {
        return false;
    }
    const algorithm = { name: "ECDSA", namedCurve: "P-256", hash: "SHA-256" };
    const key = await crypto.subtle.importKey("spki", fromBase64(ballotBox.signingKey), algorithm, false, ["verify"]);
    return crypto.subtle.verify(algorithm, key, fromBase64(signature),
        new TextEncoder().encode(`RECEIPT\n${electionId}\n${ballotHash}`));
}

function fromBase64(text) {
    return Uint8Array.from(atob(text), c => c.charCodeAt(0));
}

async function encrypt(store, saved, election, optionId) {
    const { ballot, receiptHash } = await encryptBallot({
        electionId: election.electionId,
        optionIds: optionIds(election),
        chosenOption: optionId,
        electionKey: election.electionKey,
        tokenValue: saved.value
    });
    const pending = { ...saved, ballot, receiptHash };
    store.write(pending);
    return pending;
}

async function send(ballotBox, store, { ballot, receiptHash, ...saved }) {
    try {
        return await ballotBox.send(ballot, { value: saved.value, signature: saved.signature });
    } catch (error) {
        if (error.reason === "MALFORMED_BALLOT") {
            // Never saved by the ballot box: the student can vote again with the same token
            store.write(saved);
        } else if (error.reason === "TOKEN_ALREADY_USED") {
            // The token will be public with that ballot: it must not stay here next to the student
            store.clear();
        }
        throw error.reason ? new BallotRefused(error.reason, receiptHash) : error;
    }
}
