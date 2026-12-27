// Encryption of the ballot in the voter's browser: no server ever sees the choice (RNF1).
// One exponential ElGamal ciphertext per option, a proof that each one encrypts 0 or 1 and a
// proof that their sum is 1. Same format as BallotEncryptor and BallotVerifier in openurna-core.

import { ELEMENT_BYTES, EXPONENT_BYTES, G, P, Q, bytesToHex, isInSubgroup, mod, power, randomExponent, toHex }
    from "./group.js";

const G_INVERSE = power(G, Q - 1n);

/** The election has no valid public key, so nothing can be encrypted. */
export class EncryptionNotAvailable extends Error {
}

/**
 * Encrypts one ballot in this browser. The random numbers are never returned or saved:
 * they would prove how the voter voted.
 *
 * @param electionId   id of the election
 * @param optionIds    all the options, in ballot order
 * @param chosenOption one of them
 * @param electionKey  public key of the election, in hexadecimal
 * @param tokenValue   value of the voting token, in Base64
 * @returns { ballot, receiptHash }, where ballot has the JSON format of the VOTE entry
 */
export async function encryptBallot({ electionId, optionIds, chosenOption, electionKey, tokenValue }) {
    if (!optionIds.includes(chosenOption)) {
        throw new Error("The chosen option is not on the ballot");
    }
    const h = readElectionKey(electionKey);
    const context = [text(electionId), withLength(fromBase64(tokenValue))];

    const selections = [];
    let randomnessSum = 0n;
    let product1 = 1n;
    let product2 = 1n;
    for (const optionId of optionIds) {
        const chosen = optionId === chosenOption;
        const r = randomExponent();
        const c1 = power(G, r);
        const c2 = chosen ? power(h, r) * G % P : power(h, r);
        selections.push({
            optionId,
            ciphertext: { c1: toHex(c1, ELEMENT_BYTES), c2: toHex(c2, ELEMENT_BYTES) },
            proof: await proveBinary(chosen, r, c1, c2, h, [...context, text(optionId)])
        });
        randomnessSum = mod(randomnessSum + r, Q);
        product1 = product1 * c1 % P;
        product2 = product2 * c2 % P;
    }
    const sumProof = await proveSum(randomnessSum, product1, product2, h, context);
    const ballot = { electionId, selections, sumProof };
    return { ballot, receiptHash: await receiptHash(ballot) };
}

/** Same value as EncryptedBallot.receiptHash() in Java. */
export async function receiptHash({ electionId, selections, sumProof }) {
    return bytesToHex(await sha256([
        text(electionId),
        int32(selections.length),
        ...selections.flatMap(({ optionId, ciphertext, proof }) => [
            text(optionId),
            fromHex(ciphertext.c1), fromHex(ciphertext.c2),
            fromHex(proof.challenge0), fromHex(proof.challenge1),
            fromHex(proof.response0), fromHex(proof.response1)
        ]),
        fromHex(sumProof.challenge), fromHex(sumProof.response)
    ]));
}

/** With a wrong key the vote could not be counted, or could be read by somebody. */
function readElectionKey(electionKey) {
    if (!/^[0-9a-f]{1024}$/.test(electionKey ?? "")) {
        throw new EncryptionNotAvailable("The election has no public key");
    }
    const h = BigInt("0x" + electionKey);
    if (h === 1n || !isInSubgroup(h)) {
        throw new EncryptionNotAvailable("The public key of the election is not valid");
    }
    return h;
}

/** Real proof for the encrypted value, simulated proof for the other one: they look the same. */
async function proveBinary(chosen, r, c1, c2, h, context) {
    const u = randomExponent();
    const real = [power(G, u), power(h, u)];

    const fakeChallenge = randomExponent();
    const fakeResponse = randomExponent();
    const fakeElement = chosen ? c2 : c2 * G_INVERSE % P;
    const fake = [
        power(G, fakeResponse) * power(c1, fakeChallenge) % P,
        power(h, fakeResponse) * power(fakeElement, fakeChallenge) % P
    ];

    const commitments = chosen ? [...fake, ...real] : [...real, ...fake];
    const total = await challenge("openurna-binary-proof", context, [h, c1, c2, ...commitments]);
    const realChallenge = mod(total - fakeChallenge, Q);
    const realResponse = mod(u - realChallenge * r, Q);
    const [first, second] = chosen
        ? [[fakeChallenge, fakeResponse], [realChallenge, realResponse]]
        : [[realChallenge, realResponse], [fakeChallenge, fakeResponse]];
    return {
        challenge0: toHex(first[0], EXPONENT_BYTES),
        challenge1: toHex(second[0], EXPONENT_BYTES),
        response0: toHex(first[1], EXPONENT_BYTES),
        response1: toHex(second[1], EXPONENT_BYTES)
    };
}

/** Exactly one option was chosen: the product of all the ciphertexts encrypts 1. */
async function proveSum(randomnessSum, product1, product2, h, context) {
    const u = randomExponent();
    const e = await challenge("openurna-sum-proof", context, [h, product1, product2, power(G, u), power(h, u)]);
    return {
        challenge: toHex(e, EXPONENT_BYTES),
        response: toHex(mod(u - e * randomnessSum, Q), EXPONENT_BYTES)
    };
}

/** Challenge of a proof (Fiat-Shamir), as in ProofChallenges. */
async function challenge(label, context, elements) {
    const hash = await sha256([
        text(label), ...context, ...elements.map(element => fromHex(toHex(element, ELEMENT_BYTES)))]);
    return BigInt("0x" + bytesToHex(hash)) % Q;
}

// Encoding rules of CanonicalEncoding: texts and byte arrays start with their length

function text(value) {
    return withLength(new TextEncoder().encode(value));
}

function withLength(bytes) {
    return concat([int32(bytes.length), bytes]);
}

function int32(value) {
    const bytes = new Uint8Array(4);
    new DataView(bytes.buffer).setInt32(0, value);
    return bytes;
}

function fromHex(hex) {
    return Uint8Array.from(hex.match(/../g), pair => parseInt(pair, 16));
}

function fromBase64(value) {
    return Uint8Array.from(atob(value), character => character.charCodeAt(0));
}

function concat(parts) {
    const bytes = new Uint8Array(parts.reduce((length, part) => length + part.length, 0));
    let offset = 0;
    for (const part of parts) {
        bytes.set(part, offset);
        offset += part.length;
    }
    return bytes;
}

async function sha256(parts) {
    return new Uint8Array(await crypto.subtle.digest("SHA-256", concat(parts)));
}