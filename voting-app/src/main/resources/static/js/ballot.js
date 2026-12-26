// Encryption and sending of the ballot (RF5). Provisional: it needs the encryption
// module with the proofs and the endpoint of the ballot box.

export class BallotNotAvailable extends Error {
}

/**
 * Encrypts the choice and sends it with the token to the ballot box, always with
 * credentials: "omit", so the session of the identity server is not sent along.
 *
 * @param electionId id of the election
 * @param optionId   chosen option, as in BallotOption
 * @param token      { value, signature } in Base64, as in VotingToken
 * @returns hash of the encrypted ballot, that is the receipt
 */
export async function castBallot(electionId, optionId, token) {
    throw new BallotNotAvailable("The encryption module is not available yet");
}
