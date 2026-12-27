package it.poliba.openurna.scrutineer.replica;

/** An entry does not agree with the local copy: somebody changed, removed or replaced it. */
class ReplicaException extends RuntimeException {

    ReplicaException(String message) {
        super(message);
    }
}
