package it.poliba.openurna.bulletin;

import io.micrometer.core.instrument.MeterRegistry;
import it.poliba.openurna.core.bulletin.EntryRecord;

/** Counts the published entries of each type, readable in {@code /actuator/metrics/openurna.entries}. */
class MonitoringObserver implements EntryObserver {

    private final MeterRegistry metrics;

    MonitoringObserver(MeterRegistry metrics) {
        this.metrics = metrics;
    }

    @Override
    public void onNewEntry(EntryRecord entry) {
        metrics.counter("openurna.entries", "type", entry.type().name()).increment();
    }
}