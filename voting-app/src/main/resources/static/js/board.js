// Reads the bulletin board, which is public: no login and no cookie is sent to it.

/** An entry with its content already decoded. */
function decode(entry) {
    const bytes = Uint8Array.from(atob(entry.payload), c => c.charCodeAt(0));
    return { sequence: entry.sequence, content: JSON.parse(new TextDecoder().decode(bytes)) };
}

export class BulletinBoard {

    constructor(address) {
        this.address = address;
    }

    /** Last entry of a type, or null if there is none. */
    async latest(type) {
        const response = await this.#get(`/entries/latest?type=${type}`);
        return response.status === 404 ? null : decode(await response.json());
    }

    /**
     * True if a ballot with this receipt is on the board. All the receipts are downloaded and
     * compared here: the board does not learn which one the student is looking for (RF7).
     */
    async hasReceipt(receiptHash) {
        const response = await this.#get("/receipts");
        if (response.status === 404) {
            throw new Error("The bulletin board does not list the receipts");
        }
        return (await response.json()).includes(receiptHash);
    }

    async #get(path) {
        const response = await fetch(this.address + path, { credentials: "omit", cache: "no-store" });
        if (!response.ok && response.status !== 404) {
            throw new Error(`The bulletin board answered ${response.status}`);
        }
        return response;
    }
}
