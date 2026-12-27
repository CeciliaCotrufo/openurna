// Search of a receipt on the bulletin board (RF7), used after the vote and in its own page.

/** Searches the receipt and writes the answer in the element. The receipt never leaves this browser. */
export async function searchReceipt(board, receipt, answer) {
    let found = false;
    try {
        found = await board.hasReceipt(receipt);
        answer.textContent = found ? "Il tuo voto è sulla bacheca."
            : "Questa ricevuta non è ancora sulla bacheca. I voti compaiono dopo alcuni minuti, al più tardi "
                + "poco dopo la chiusura. Se il voto è chiuso da tempo, porta la ricevuta alla commissione elettorale.";
    } catch (error) {
        console.error(error);
        answer.textContent = "La bacheca non risponde. Riprova tra poco.";
    }
    answer.className = found ? "success" : "problem";
    answer.hidden = false;
}
