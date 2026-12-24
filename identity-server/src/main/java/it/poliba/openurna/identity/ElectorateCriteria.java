package it.poliba.openurna.identity;

import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Electorate criteria of the election (RF1): the departments whose enrolled
 * students can vote.
 * <p>
 * Provisional source: the {@code openurna.electorate.*} properties. The values
 * will come from the election configuration set by the electoral commission.
 *
 * @param departments department codes, e.g. {@code DEI}
 */
@ConfigurationProperties("openurna.electorate")
public record ElectorateCriteria(Set<String> departments) {

    public ElectorateCriteria {
        if (departments == null || departments.isEmpty()) {
            throw new IllegalArgumentException("openurna.electorate.departments must not be empty");
        }
        departments = Set.copyOf(departments);
    }
}