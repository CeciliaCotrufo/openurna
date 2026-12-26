// Encryption and sending of the ballot (RF5). Provisional: it needs the encryption
// module with the proofs and the endpoint of the ballot box.

export class BallotNotAvailable extends Error {
}

/**
 * Encrypts the choice and sends it with the token to the ballot box, always with
 * credentials: "omit", so the session of the identity server is not sent along.
 *
 * @param election   from readElection: its id, its options and the key that encrypts the ballots
 * @param optionId   chosen option, as in BallotOption
 * @param token      { value, signature } in Base64, as in VotingToken
 * @returns hash of the encrypted ballot, that is the receipt
 */
export async function castBallot(election, optionId, token) {
    throw new BallotNotAvailable("The encryption module is not available yet");
}
