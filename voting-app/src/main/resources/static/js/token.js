// Anonymous voting token (RF4): a random value signed by the identity server without
// seeing it. Blind RSA signature, RFC 9474, RSABSSA-SHA384-PSS-Deterministic.

import { RSABSSA } from "../vendor/blindrsa-ts.js";

const VALUE_BYTES = 32;
const suite = RSABSSA.SHA384.PSS.Deterministic();

/**
 * Keeps the token of one student in this browser. Losing it means losing the vote,
 * because the identity server does not issue a second one.
 */
export class TokenStore {

    constructor(electionId, studentId) {
        this.name = `openurna.token.${electionId}.${studentId}`;
    }

    /** What is saved, if it belongs to the current key of the election. */
    read(publicKey) {
        const saved = JSON.parse(localStorage.getItem(this.name));
        return saved?.publicKey === publicKey ? saved : null;
    }

    write(content) {
        localStorage.setItem(this.name, JSON.stringify(content));
    }

    clear() {
        localStorage.removeItem(this.name);
    }
}

/** The signed token as { value, signature } in Base64, or null if it was not obtained yet. */
export function savedToken(store, publicKey) {
    const saved = store.read(publicKey);
    return saved?.signature ? { value: saved.value, signature: saved.signature } : null;
}

/**
 * Obtains the signed token. If the connection drops, calling it again repeats the same
 * request, and the server answers with the same signature.
 */
export async function obtainToken(identityServer, store, publicKey) {
    // One tab at a time: two different requests would waste the student's only token
    return navigator.locks.request(store.name, async () => {
        const ready = savedToken(store, publicKey);
        if (ready) {
            return ready;
        }
        const key = await importKey(publicKey);
        // Saved before sending it: without the inverse the signature is useless
        const pending = store.read(publicKey) ?? await blindNewValue(key, publicKey, store);
        const blindSignature = await identityServer.blindSign(pending.blindedMessage);
        // finalize also checks the signature
        const signature = await suite.finalize(
            key, fromBase64(pending.value), fromBase64(blindSignature), fromBase64(pending.inverse));
        const token = { value: pending.value, signature: toBase64(signature) };
        // The blinded message, known to the identity server, is not kept: it would link token and student
        store.write({ publicKey, ...token });
        return token;
    });
}

async function blindNewValue(key, publicKey, store) {
    const value = crypto.getRandomValues(new Uint8Array(VALUE_BYTES));
    const { blindedMsg, inv } = await suite.blind(key, value);
    const pending = {
        publicKey,
        value: toBase64(value),
        blindedMessage: toBase64(blindedMsg),
        inverse: toBase64(inv)
    };
    store.write(pending);
    return pending;
}

function importKey(publicKey) {
    return crypto.subtle.importKey(
        "spki", fromBase64(publicKey), { name: "RSA-PSS", hash: "SHA-384" }, true, ["verify"]);
}

function toBase64(bytes) {
    return btoa(String.fromCharCode(...bytes));
}

function fromBase64(text) {
    return Uint8Array.from(atob(text), c => c.charCodeAt(0));
}
