package it.poliba.openurna.scrutineer.replica;

import it.poliba.openurna.core.bulletin.EntryRecord;

import java.util.List;

/** The bulletin board, as read by a node. */
interface BoardSource {

    /**
     * One page of entries in order, starting from a sequence number; empty after the last one.
     *
     * @throws UnreachableException if the board does not answer
     */
    List<EntryRecord> page(long from);
}
