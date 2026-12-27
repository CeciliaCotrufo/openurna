package it.poliba.openurna.commission.nodes;

/**
 * A scrutineer node does not answer or gives a wrong answer. The message is shown to the
 * commission, so it is in Italian.
 */
public class NodeException extends RuntimeException {

    public NodeException(String message) {
        super(message);
    }

    public NodeException(String message, Throwable cause) {
        super(message, cause);
    }
}
