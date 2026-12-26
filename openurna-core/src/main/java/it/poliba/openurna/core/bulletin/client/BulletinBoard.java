package it.poliba.openurna.core.bulletin.client;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;

import java.util.List;
import java.util.Optional;

/**
 * The bulletin board as seen by the components that write on it. Publishing the same
 * content twice is safe: the board returns the entry that already exists.
 */
public interface BulletinBoard {

    /**
     * Publishes a content already written in JSON.
     *
     * @throws BulletinBoardException if the board refuses it or does not answer
     */
    void publishJson(EntryType type, byte[] json);

    default void publish(EntryType type, Object payload) {
        publishJson(type, BulletinJson.write(payload));
    }

    /**
     * Rebuilds the current election from CONFIG and the last PHASE_CHANGE; empty if no
     * election was published.
     *
     * @throws BulletinBoardException if the board does not answer
     */
    Optional<PublishedElection> currentElection();

    /** The last entry of a type; empty if there is none. */
    Optional<BoardEntry> latest(EntryType type);

    /** All the entries from a position to the end of the board, in order. */
    List<BoardEntry> entriesFrom(long sequence);
}
