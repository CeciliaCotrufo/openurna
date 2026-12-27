package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.payload.DkgMessage;

/** Another scrutineer node, as seen by this one. */
interface OtherNode {

    /** Number of the scrutineer, from 1. */
    int index();

    /**
     * Sends a message to the node.
     *
     * @return false if the node does not answer or has not started this attempt yet: try again
     * @throws DkgException if the node refuses the message
     */
    boolean deliver(DkgMessage message);
}