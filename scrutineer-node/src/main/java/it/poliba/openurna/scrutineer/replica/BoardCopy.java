package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.EntryRecord;

import java.util.List;

/** The local copy of the board, as seen by the rest of the node. */
public interface BoardCopy {

    /** All the entries of the copy, in order. */
    List<EntryRecord> entries();

    /** Compares the copy with the board and with the other nodes, and reads the new entries. */
    void verify();

    /** True if the board that we read is not the one of the copy: this node must not decrypt it. */
    boolean disagreesWithTheBoard();

    ReplicaStatus status();
}
