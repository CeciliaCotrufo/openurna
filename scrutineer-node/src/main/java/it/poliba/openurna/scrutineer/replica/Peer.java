package it.poliba.openurna.scrutineer.replica;

import java.util.Optional;

/** The copy of another scrutineer node. */
interface Peer {

    /** Name shown to the scrutineer, for example {@code scrutineer-2}. */
    String name();

    /** Hash of an entry in the copy of the node; empty if it does not have it yet or does not answer. */
    Optional<String> hashAt(long sequence);
}
