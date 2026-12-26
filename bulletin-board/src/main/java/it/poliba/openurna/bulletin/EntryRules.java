package it.poliba.openurna.bulletin;

import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.bulletin.payload.ResultPayload;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.election.ElectionPhase;
import org.springframework.stereotype.Component;
import it.poliba.openurna.core.bulletin.payload.PartialDecryptionPayload;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Rules on what can be added to the board, based only on the entries already published.
 * The board can contain more elections, one after the other: the current one starts from
 * the last CONFIG entry.
 */
@Component
class EntryRules {

    private final EntryRepository repository;

    EntryRules(EntryRepository repository) {
        this.repository = repository;
    }

    /** @throws EntryConflictException if the entry cannot be accepted now */
    void check(EntryType type, EntryContent content) {
        Optional<EntryRecord> lastConfig = repository.latest(EntryType.CONFIG);
        if (type == EntryType.CONFIG) {
            require(lastConfig.isEmpty() || phaseOf(lastConfig.get()) == ElectionPhase.PUBLISHED,
                    "The current election is not finished");
            return;
        }
        EntryRecord config = lastConfig.orElseThrow(() -> new EntryConflictException("There is no election"));
        require(electionIdOf(config).equals(content.electionId()), "This is not the current election");

        ElectionPhase phase = phaseOf(config);
        switch (content.payload()) {
            case PhaseChangePayload change -> checkPhaseChange(change, phase, config);
            case VotePayload vote -> checkVote(phase, config);
            case IssuedCountPayload issued -> checkIssuedCount(issued, phase, config);
            case SealPayload seal -> checkSeal(seal, phase, config);
            case PartialDecryptionPayload partial -> checkPartialDecryption(partial, phase, config);
            case ResultPayload result -> require(
                    phase == ElectionPhase.TALLYING || phase == ElectionPhase.PUBLISHED, "The tally has not started");
            default -> throw new IllegalStateException("No rule for " + type);
        }
    }

    /** Phases only move forward, one at a time, and the tally starts from a sealed board (RF10, RF11). */
    private void checkPhaseChange(PhaseChangePayload change, ElectionPhase phase, EntryRecord config) {
        ElectionPhase expected = switch (phase) {
            case CONFIGURING -> ElectionPhase.OPEN;
            case OPEN -> ElectionPhase.CLOSED;
            case CLOSED -> ElectionPhase.TALLYING;
            case TALLYING -> ElectionPhase.PUBLISHED;
            case PUBLISHED -> null;
        };
        require(change.phase() == expected, "The phase cannot change from " + phase + " to " + change.phase());
        require(expected != ElectionPhase.TALLYING || isSealed(config), "The board is not sealed yet");
    }

    /** After the closing the ballot box still publishes the votes in its queue, until SEAL. */
    private void checkVote(ElectionPhase phase, EntryRecord config) {
        require(phase == ElectionPhase.OPEN || phase == ElectionPhase.CLOSED, "The vote is not open");
        require(!isSealed(config), "The board is sealed");
    }

    private void checkIssuedCount(IssuedCountPayload issued, ElectionPhase phase, EntryRecord config) {
        require(phase == ElectionPhase.OPEN || phase == ElectionPhase.CLOSED, "The vote is not open");
        require(!issued.finalCount() || phase == ElectionPhase.CLOSED, "The final count comes after the closing");
        lastIssuedCount(config).ifPresent(last -> {
            require(!last.finalCount(), "The final count was already published");
            require(issued.count() >= last.count(), "The number of issued tokens cannot decrease");
        });
    }

    /** Votes cannot be more than the issued tokens (RNF3). */
    private void checkSeal(SealPayload seal, ElectionPhase phase, EntryRecord config) {
        require(phase == ElectionPhase.CLOSED, "The vote is not closed");
        require(!isSealed(config), "The board is already sealed");
        IssuedCountPayload issued = lastIssuedCount(config).filter(IssuedCountPayload::finalCount)
                .orElseThrow(() -> new EntryConflictException("The final count of the tokens is missing"));
        int votes = repository.countVotes(seal.electionId());
        require(seal.voteCount() == votes, "The board has " + votes + " votes, not " + seal.voteCount());
        require(votes <= issued.count(), "There are more votes than issued tokens");
    }

    /** A node decrypts only the totals of the sealed board (RF11). */
    private void checkPartialDecryption(PartialDecryptionPayload partial, ElectionPhase phase, EntryRecord config) {
        require(phase == ElectionPhase.TALLYING, "The tally is not in progress");
        String sealHash = latestOf(EntryType.SEAL, config).map(EntryRecord::hash).orElse(null);
        require(partial.sealHash().equals(sealHash), "The decryption is about another board");
    }

    private ElectionPhase phaseOf(EntryRecord config) {
        return latestOf(EntryType.PHASE_CHANGE, config)
                .map(entry -> ((PhaseChangePayload) read(entry).payload()).phase())
                .orElse(ElectionPhase.CONFIGURING);
    }

    private Optional<IssuedCountPayload> lastIssuedCount(EntryRecord config) {
        return latestOf(EntryType.ISSUED_COUNT, config).map(entry -> (IssuedCountPayload) read(entry).payload());
    }

    private boolean isSealed(EntryRecord config) {
        return latestOf(EntryType.SEAL, config).isPresent();
    }

    /** Last entry of a type in the current election; older entries belong to previous elections. */
    private Optional<EntryRecord> latestOf(EntryType type, EntryRecord config) {
        return repository.latest(type).filter(entry -> entry.sequence() > config.sequence());
    }

    private static String electionIdOf(EntryRecord config) {
        return read(config).electionId();
    }

    private static EntryContent read(EntryRecord entry) {
        return EntryContent.read(entry.type(), entry.payloadJson().getBytes(StandardCharsets.UTF_8));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new EntryConflictException(message);
        }
    }
}