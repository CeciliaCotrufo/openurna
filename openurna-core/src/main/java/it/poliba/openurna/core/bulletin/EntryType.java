package it.poliba.openurna.core.bulletin;

import java.util.regex.Pattern;

/**
 * Types of entries that can be appended to the bulletin board, each with the only components
 * that can write it.
 */
public enum EntryType {
    CONFIG("commission-panel"),
    PHASE_CHANGE("commission-panel"),
    VOTE("ballot-box-\\d+"),
    ISSUED_COUNT("identity-server"),
    SEAL("ballot-box-\\d+"),
    PARTIAL_DECRYPTION("scrutineer-\\d+"),
    RESULT("commission-panel");

    private final Pattern writers;

    EntryType(String writers) {
        this.writers = Pattern.compile(writers);
    }

    /** @param component name in the certificate of the component, for example {@code ballot-box-1} */
    public boolean canBeWrittenBy(String component) {
        return writers.matcher(component).matches();
    }
}
