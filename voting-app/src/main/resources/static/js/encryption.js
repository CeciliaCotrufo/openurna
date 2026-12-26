// Provisional: to be replaced with the encryption module of the ballot and its proofs.

export class EncryptionNotAvailable extends Error {
}

/**
 * Encrypts one ballot in this browser.
 *
 * @param electionId   id of the election
 * @param optionIds    all the options, in ballot order
 * @param chosenOption one of them
 * @param electionKey  public key of the election, in hexadecimal
 * @param tokenValue   value of the voting token, in Base64
 * @returns { ballot, receiptHash }, where ballot has the JSON format of the VOTE entry
 */
export async function encryptBallot({ electionId, optionIds, chosenOption, electionKey, tokenValue }) {
    throw new EncryptionNotAvailable("The encryption module is not available yet");
}
