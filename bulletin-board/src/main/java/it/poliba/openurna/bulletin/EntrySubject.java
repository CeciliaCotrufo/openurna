package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;

/** Observer pattern: the object that is observed. It does not know what its observers do. */
public interface EntrySubject {

    void attach(EntryObserver observer);

    void detach(EntryObserver observer);

    void notifyObservers(EntryRecord entry);
}