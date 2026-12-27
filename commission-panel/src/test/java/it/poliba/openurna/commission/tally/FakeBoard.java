package it.poliba.openurna.commission.tally;

import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.client.BoardEntry;
import it.poliba.openurna.core.bulletin.client.BulletinBoard;
import it.poliba.openurna.core.bulletin.client.PublishedElection;
import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.bulletin.payload.ConfigPayload;
import it.poliba.openurna.core.bulletin.payload.PhaseChangePayload;
import it.poliba.openurna.core.election.ElectionPhase;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Bulletin board kept in memory. The hash of an entry is simply "hash-" and its position. */
public class FakeBoard implements BulletinBoard {

    public final List<BoardEntry> entries = new ArrayList<>();

    @Override
    public void publishJson(EntryType type, byte[] json) {
        add(type, json, "commission-panel");
    }

    void add(EntryType type, Object payload, String sender) {
        add(type, BulletinJson.write(payload), sender);
    }

    private void add(EntryType type, byte[] json, String sender) {
        entries.add(new BoardEntry(type, entries.size(), json, sender, "hash-" + entries.size()));
    }

    @Override
    public Optional<BoardEntry> latest(EntryType type) {
        return entries.reversed().stream().filter(entry -> entry.type() == type).findFirst();
    }

    @Override
    public List<BoardEntry> entriesFrom(long sequence) {
        return entries.stream().filter(entry -> entry.sequence() >= sequence).toList();
    }

    @Override
    public Optional<PublishedElection> currentElection() {
        return latest(EntryType.CONFIG).map(config -> new PublishedElection(config.read(ConfigPayload.class),
                latest(EntryType.PHASE_CHANGE)
                        .map(change -> change.read(PhaseChangePayload.class).phase())
                        .orElse(ElectionPhase.CONFIGURING)));
    }
}
