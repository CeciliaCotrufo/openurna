// Election shown on the ballot. Provisional: these data will come from the CONFIG entry
// of the bulletin board. The option ids are the same as BallotOption in openurna-core.

const BLANK_ID = "BLANK";

export async function readElection() {
    return {
        title: "Consiglio di Dipartimento DEI",
        lists: [
            {
                id: "lista-1",
                name: "Lista A",
                candidates: [
                    { id: "candidato-1", name: "Candidato A1" },
                    { id: "candidato-2", name: "Candidato A2" }
                ]
            },
            { id: "lista-2", name: "Lista B", candidates: [{ id: "candidato-1", name: "Candidato B1" }] }
        ]
    };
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
