package it.poliba.openurna.core.bulletin.client;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import tools.jackson.core.JacksonException;

/**
 * An entry read from the bulletin board, with the fields used by the components. The other
 * ones are needed only to verify the chain.
 *
 * @param payload content, written in the JSON of the API as Base64
 * @param sender  component that wrote it, taken by the board from its certificate
 */
public record BoardEntry(EntryType type, long sequence, byte[] payload, String sender, String hash) {

    /** @throws BulletinBoardException if the content does not have the expected format */
    public <T> T read(Class<T> payloadType) {
        try {
            return BulletinJson.read(payload, payloadType);
        } catch (JacksonException e) {
            throw BulletinBoardException.unavailable("unreadable entry " + sequence, e);
        }
    }
}
