package it.poliba.openurna.core.crypto;

/** Signs data on behalf of a component. */
public interface Signer {
    byte[] sign(byte[] data);
}
