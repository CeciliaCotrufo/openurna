// Election shown on the ballot, read from the bulletin board. The option ids are the
// same as BallotOption in openurna-core.

const BLANK_ID = "BLANK";

/**
 * Current election with its phase, or null if the commission has not published one yet.
 * An entry that comes before CONFIG belongs to a previous election.
 */
export async function readElection(board) {
    const config = await board.latest("CONFIG");
    if (!config) {
        return null;
    }
    const change = await board.latest("PHASE_CHANGE");
    const { election, tokenKey, electionKey, ballotBoxes } = config.content;
    return {
        ...election,
        tokenKey,
        electionKey,
        ballotBoxes,
        phase: change?.sequence > config.sequence ? change.content.phase : "CONFIGURING"
    };
}

/** Result of the election, on the board from the PUBLISHED phase on. */
export async function readResult(board, election) {
    const entry = await board.latest("RESULT");
    if (entry?.content.electionId !== election.electionId) {
        throw new Error("The result of this election is missing");
    }
    return entry.content.result;
}

/** Options in ballot order, grouped as they are shown to the student. */
export function ballotGroups(election) {
    const lists = election.lists.map(list => ({
        name: list.name,
        options: [
            { id: list.id, label: "Solo la lista", choice: list.name },
            ...list.candidates.map(candidate => ({
                id: `${list.id}:${candidate.id}`,
                label: candidate.name,
                choice: `${list.name}, ${candidate.name}`
            }))
        ]
    }));
    return [...lists, {
        name: "Nessuna lista",
        options: [{ id: BLANK_ID, label: "Scheda bianca", choice: "Scheda bianca" }]
    }];
}

/** Ids of all the options in ballot order, the same as ElectionConfig.options(). */
export function optionIds(election) {
    return ballotGroups(election).flatMap(group => group.options.map(option => option.id));
}

/** Rows of the result table, in ballot order: name, votes, seats, elected or not. */
export function resultRows(election, result) {
    const rows = election.lists.flatMap(list => [
        { name: list.name, isList: true, votes: result.votesByList[list.id], seats: result.seatsByList[list.id] },
        ...list.candidates.map(candidate => {
            const id = `${list.id}:${candidate.id}`;
            return {
                name: candidate.name,
                votes: result.votesByCandidate[id],
                elected: result.electedCandidates.includes(id)
            };
        })
    ]);
    return [...rows, { name: "Schede bianche", isList: true, votes: result.blankVotes }];
}
