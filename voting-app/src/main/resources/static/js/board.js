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
        const response = await fetch(`${this.address}/entries/latest?type=${type}`, {
            credentials: "omit",
            cache: "no-store"
        });
        if (response.status === 404) {
            return null;
        }
        if (!response.ok) {
            throw new Error(`The bulletin board answered ${response.status}`);
        }
        return decode(await response.json());
    }
}
