package it.poliba.openurna.scrutineer.replica;

import java.time.Instant;
import java.util.Map;

/**
 * State of the local copy, for the scrutineer and for the monitoring.
 *
 * @param entries   number of entries in the copy
 * @param lastHash  hash of the last one; null if the copy is empty
 * @param lastCheck when the copy was last compared; null if it never happened
 * @param problems  who does not agree with this copy, and why; empty if everything is fine
 */
public record ReplicaStatus(int entries, String lastHash, Instant lastCheck, Map<String, String> problems) {
}
