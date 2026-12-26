
package it.poliba.openurna.core.election;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * What the commission decides before the vote (RF1). It cannot be modified
 * after creation and contains no cryptographic data: the keys are added by the
 * CONFIG entry of the bulletin board.
 *
 * @param departments  departments whose students can vote
 * @param lists        competing lists, in ballot paper order
 * @param seats        number of seats to assign
 * @param opensAt      planned opening; the phase is changed by the commission
 * @param closesAt     planned closing; the phase is changed by the commission
 * @param countingRule name of the counting rule, for example LIST_PLURALITY
 */
public record ElectionConfig(
        String electionId,
        String title,
        List<String> departments,
        List<ElectoralList> lists,
        int seats,
        Instant opensAt,
        Instant closesAt,
        String countingRule) {

    public ElectionConfig {
        BallotOption.requireValidId(electionId);
        requireText(title, "title");
        requireText(countingRule, "counting rule");
        departments = List.copyOf(departments);
        lists = List.copyOf(lists);
        if (departments.isEmpty() || lists.isEmpty()) {
            throw new IllegalArgumentException("At least one department and one list are required");
        }
        departments.forEach(department -> requireText(department, "department"));
        requireDistinct(departments, "department");
        requireDistinct(lists.stream().map(ElectoralList::id).toList(), "list id");
        if (seats < 1) {
            throw new IllegalArgumentException("At least one seat is required");
        }
        Objects.requireNonNull(opensAt, "opensAt");
        Objects.requireNonNull(closesAt, "closesAt");
        if (!closesAt.isAfter(opensAt)) {
            throw new IllegalArgumentException("The closing must come after the opening");
        }
    }

    /**
     * Returns every option of the ballot paper, always in the same order: each
     * list followed by its candidates, and the blank ballot at the end.
     */
    public List<BallotOption> options() {
        List<BallotOption> options = new ArrayList<>();
        for (ElectoralList list : lists) {
            options.add(new BallotOption(list.id(), null));
            for (Candidate candidate : list.candidates()) {
                options.add(new BallotOption(list.id(), candidate.id()));
            }
        }
        options.add(BallotOption.BLANK);
        return List.copyOf(options);
    }

    static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing " + field);
        }
    }

    static void requireDistinct(List<String> values, String field) {
        if (new HashSet<>(values).size() != values.size()) {
            throw new IllegalArgumentException("Duplicate " + field);
        }
    }
}

