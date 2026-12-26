// Page that searches a receipt kept by the student (RF7).

import { BulletinBoard } from "./board.js";
import { searchReceipt } from "./receipt-search.js";

const board = new BulletinBoard(document.querySelector("main").dataset.bulletinBoard);
const input = document.getElementById("receipt");
const answer = document.getElementById("answer");
const button = document.querySelector("form button");

document.querySelector("form").addEventListener("submit", async event => {
    event.preventDefault();
    const receipt = input.value.trim().toLowerCase();
    if (!/^[0-9a-f]{64}$/.test(receipt)) {
        answer.textContent = "Una ricevuta ha 64 caratteri, solo numeri e lettere dalla a alla f. "
            + "Controlla di averla copiata tutta.";
        answer.className = "problem";
        answer.hidden = false;
        return;
    }
    button.disabled = true;
    await searchReceipt(board, receipt, answer);
    button.disabled = false;
});
