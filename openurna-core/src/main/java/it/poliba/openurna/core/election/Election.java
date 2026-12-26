package it.poliba.openurna.core.election;

import it.poliba.openurna.core.crypto.EncryptedBallot;

import java.util.Objects;

/**
 * An election and its current phase: Context role of the State pattern.
 * Every operation is delegated to the current state, which refuses it when the
 * phase is wrong. Phases only move forward. No network call is made here: the
 * commission panel publishes PHASE_CHANGE and the ballot box publishes SEAL.
 * Instances are not shared between threads.
 */
public final class Election {

    private ElectionState state;
    private ElectionConfig config;

    /** Creates an election still to be configured. */
    public Election() {
        this(new ConfiguringState(), null);
    }

    private Election(ElectionState state, ElectionConfig config) {
        this.state = state;
        this.config = config;
    }

    /**
     * Rebuilds an election from the last phase written on the bulletin board
     * (Event Sourcing).
     */
    public static Election restore(ElectionConfig config, ElectionPhase phase) {
        Objects.requireNonNull(config, "config");
        ElectionState state = switch (phase) {
            case CONFIGURING -> new ConfiguringState();
            case OPEN -> new OpenState();
            case CLOSED -> new ClosedState();
            case TALLYING -> new TallyingState();
            case PUBLISHED -> new PublishedState();
        };
        return new Election(state, config);
    }

    public void configure(ElectionConfig config) {
        state.configure(this, config);
    }

    public void open() {
        state.open(this);
    }

    public void castBallot(EncryptedBallot ballot) {
        state.castBallot(this, ballot);
    }

    public void close() {
        state.close(this);
    }

    public void startTally(SealConfirmations confirmations) {
        state.startTally(this, confirmations);
    }

    public void publishResults() {
        state.publishResults(this);
    }

    public ElectionPhase phase() {
        return state.phase();
    }

    /** Returns the configuration, or null if the election is not configured yet. */
    public ElectionConfig config() {
        return config;
    }

    void setState(ElectionState state) {
        this.state = state;
    }

    void setConfig(ElectionConfig config) {
        this.config = config;
    }
}
