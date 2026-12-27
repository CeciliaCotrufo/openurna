package it.poliba.openurna.scrutineer.decryption;

/** This node does not decrypt. The message is shown to the scrutineer, so it is in Italian. */
class DecryptionException extends RuntimeException {

    DecryptionException(String message) {
        super(message);
    }
}
