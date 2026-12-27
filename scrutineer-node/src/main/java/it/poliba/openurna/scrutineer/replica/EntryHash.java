package it.poliba.openurna.scrutineer.replica;

/** Position and hash of an entry: thanks to the chain, the hash depends on all the entries before it. */
record EntryHash(long sequence, String hash) {
}
