package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;

/** Observer pattern: who wants to know about the new entries of the board. */
public interface EntryObserver {

    /** Called after the entry is saved. It must return immediately: the author of the entry is waiting. */
    void onNewEntry(EntryRecord entry);
}