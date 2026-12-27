// Run with: node --test voting-app/src/test/js/encryption.test.mjs

import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { EncryptionNotAvailable, encryptBallot, receiptHash }
    from "../../main/resources/static/js/encryption.js";
import { G, P, Q, mod, power } from "../../main/resources/static/js/group.js";

// The same example is checked by BallotProofsTest in openurna-core
const example = JSON.parse(readFileSync(
    new URL("../../../../openurna-core/src/test/resources/esempio-voto-cifrato.json", import.meta.url)));
const secretKey = BigInt(example.secretKey);
const h = number(example.publicKey);
const election = {
    electionId: example.ballot.electionId,
    optionIds: example.ballot.selections.map(selection => selection.optionId),
    electionKey: example.publicKey,
    tokenValue: example.tokenValue
};

function number(hex) {
    return BigInt("0x" + hex);
}

/** The test knows the secret key, so it can read a single ballot. In an election nobody can. */
function decrypt({ c1, c2 }) {
    const value = number(c2) * power(power(number(c1), secretKey), Q - 1n) % P;
    return value === 1n ? 0 : value === G ? 1 : NaN;
}

function challenge(label, optionId, elements) {
    const hash = createHash("sha256");
    const add = bytes => {
        const length = Buffer.alloc(4);
        length.writeInt32BE(bytes.length);
        hash.update(length).update(bytes);
    };
    add(Buffer.from(label));
    add(Buffer.from(election.electionId));
    add(Buffer.from(election.tokenValue, "base64"));
    if (optionId) {
        add(Buffer.from(optionId));
    }
    elements.forEach(element => hash.update(Buffer.from(element.toString(16).padStart(1024, "0"), "hex")));
    return number(hash.digest("hex")) % Q;
}

function proofsAreValid(ballot) {
    const divideByG = element => element * power(G, Q - 1n) % P;
    const commitment = (base, response, element, e) =>
        power(base, number(response)) * power(element, number(e)) % P;
    let product1 = 1n;
    let product2 = 1n;
    for (const { optionId, ciphertext, proof } of ballot.selections) {
        const c1 = number(ciphertext.c1);
        const c2 = number(ciphertext.c2);
        const expected = challenge("openurna-binary-proof", optionId, [h, c1, c2,
            commitment(G, proof.response0, c1, proof.challenge0),
            commitment(h, proof.response0, c2, proof.challenge0),
            commitment(G, proof.response1, c1, proof.challenge1),
            commitment(h, proof.response1, divideByG(c2), proof.challenge1)]);
        if (expected !== mod(number(proof.challenge0) + number(proof.challenge1), Q)) {
            return false;
        }
        product1 = product1 * c1 % P;
        product2 = product2 * c2 % P;
    }
    const { challenge: e, response } = ballot.sumProof;
    return number(e) === challenge("openurna-sum-proof", null, [h, product1, product2,
        commitment(G, response, product1, e), commitment(h, response, divideByG(product2), e)]);
}

test("the receipt is the same computed by Java", async () => {
    assert.equal(await receiptHash(example.ballot), example.receiptHash);
    assert.ok(proofsAreValid(example.ballot));
});

test("every choice is encrypted with valid proofs", async () => {
    for (const chosenOption of election.optionIds) {
        const { ballot, receiptHash: receipt } = await encryptBallot({ ...election, chosenOption });
        assert.deepEqual(ballot.selections.map(selection => selection.optionId), election.optionIds);
        assert.deepEqual(ballot.selections.map(selection => decrypt(selection.ciphertext)),
            election.optionIds.map(optionId => optionId === chosenOption ? 1 : 0));
        assert.ok(proofsAreValid(ballot));
        assert.equal(receipt, await receiptHash(ballot));
    }
});

test("the same choice never gives the same ballot", async () => {
    const first = await encryptBallot({ ...election, chosenOption: "BLANK" });
    const second = await encryptBallot({ ...election, chosenOption: "BLANK" });
    assert.notEqual(first.receiptHash, second.receiptHash);
});

test("nothing is encrypted with a wrong key or option", async () => {
    const one = "1".padStart(1024, "0");
    const outsideTheGroup = "2".padStart(1024, "0");
    for (const electionKey of [undefined, "", one, outsideTheGroup]) {
        await assert.rejects(encryptBallot({ ...election, electionKey, chosenOption: "BLANK" }),
            EncryptionNotAvailable);
    }
    await assert.rejects(encryptBallot({ ...election, chosenOption: "other" }));
});