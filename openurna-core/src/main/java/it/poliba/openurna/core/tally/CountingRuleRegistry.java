package it.poliba.openurna.core.tally;

import java.util.Map;

/**
 * Finds the counting rule from the name written in the CONFIG entry. A new rule
 * needs only a new class and a new line here.
 */
public final class CountingRuleRegistry {

    private final Map<String, CountingRule> rules = Map.of(
            "LIST_PLURALITY", new ListPluralityRule(),
            "PROPORTIONAL_DHONDT", new ProportionalDHondtRule(),
            "LIST_WITH_PREFERENCE", new ListWithPreferenceRule());

    public CountingRule get(String name) {
        CountingRule rule = rules.get(name);
        if (rule == null) {
            throw new IllegalArgumentException("Unknown counting rule: " + name);
        }
        return rule;
    }
}
