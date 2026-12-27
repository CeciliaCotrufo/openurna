package it.poliba.openurna.identity;

import java.util.Set;

/** Who can vote in the current election (RF1), decided by the electoral commission. */
@FunctionalInterface
public interface ElectorateCriteria {

    /**
     * @return codes of the departments whose enrolled students can vote, e.g. {@code DEI}
     * @throws ElectionNotPublishedException if the election is not known yet
     */
    Set<String> departments();
}
