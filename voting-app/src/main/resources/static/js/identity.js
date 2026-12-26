// Calls to the identity server. This is the only server that knows who the student is:
// it must never receive the token value or the ballot.

export class RequestRefused extends Error {
    constructor(status) {
        super(`Request refused: ${status}`);
        this.status = status;
    }
}

export class IdentityServer {

    constructor(address, electionId) {
        this.address = address;
        this.election = `/elections/${encodeURIComponent(electionId)}`;
    }

    /** Attributes of the logged-in student, or null without a login. */
    async currentStudent() {
        try {
            return await this.#call("/me");
        } catch (error) {
            if (error.status === 401) {
                return null;
            }
            throw error;
        }
    }

    async isEligible() {
        return (await this.#call("/me/eligibility")).eligible;
    }

    /** Public key of the voting tokens, in Base64. */
    async tokenKey() {
        return (await this.#call(`${this.election}/token-key`)).publicKey;
    }

    /** Signs the blinded message (Base64). Status 409: the student already has another token. */
    async blindSign(blindedMessage) {
        const answer = await this.#call(`${this.election}/blind-signatures`, {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": csrfToken() },
            body: JSON.stringify({ blindedMessage })
        });
        return answer.blindSignature;
    }

    async #call(path, options = {}) {
        const response = await fetch(this.address + path, {
            ...options,
            credentials: "include",
            redirect: "manual"
        });
        // Without a session the server redirects to the login page
        if (response.type === "opaqueredirect") {
            throw new RequestRefused(401);
        }
        if (!response.ok) {
            throw new RequestRefused(response.status);
        }
        return response.json();
    }
}

// The identity server writes this cookie; it is readable here because cookies ignore the port
function csrfToken() {
    const cookie = document.cookie.split("; ").find(c => c.startsWith("XSRF-TOKEN="));
    return cookie ? cookie.slice("XSRF-TOKEN=".length) : "";
}
