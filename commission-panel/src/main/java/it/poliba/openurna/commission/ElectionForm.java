package it.poliba.openurna.commission;

import it.poliba.openurna.core.election.Candidate;
import it.poliba.openurna.core.election.ElectionConfig;
import it.poliba.openurna.core.election.ElectoralList;
import it.poliba.openurna.core.tally.CountingRuleRegistry;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Fields of the configuration page, as the commission writes them. The ids of lists
 * and candidates are assigned by position: "lista-1", "candidato-1" and so on.
 *
 * @param departments names separated by commas
 * @param opensAt     Italian time
 * @param closesAt    Italian time
 */
public record ElectionForm(
        String electionId,
        String title,
        String departments,
        Integer seats,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime opensAt,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime closesAt,
        String countingRule,
        List<ListFields> lists) {

    private static final ZoneId ITALY = ZoneId.of("Europe/Rome");

    /** @param candidates one name on each line */
    public record ListFields(String name, String candidates) {

        static final ListFields EMPTY = new ListFields("", "");
    }

    public ElectionForm {
        lists = lists == null ? List.of() : List.copyOf(lists);
    }

    static ElectionForm empty() {
        return new ElectionForm("", "", "", 1, null, null, "LIST_WITH_PREFERENCE",
                List.of(ListFields.EMPTY, ListFields.EMPTY));
    }

    static ElectionForm from(ElectionConfig config) {
        List<ListFields> lists = config.lists().stream()
                .map(list -> new ListFields(list.name(),
                        list.candidates().stream().map(Candidate::name).collect(Collectors.joining("\n"))))
                .toList();
        return new ElectionForm(config.electionId(), config.title(), String.join(", ", config.departments()),
                config.seats(), LocalDateTime.ofInstant(config.opensAt(), ITALY),
                LocalDateTime.ofInstant(config.closesAt(), ITALY), config.countingRule(), lists);
    }

    ElectionForm withAnotherList() {
        return new ElectionForm(electionId, title, departments, seats, opensAt, closesAt, countingRule,
                Stream.concat(lists.stream(), Stream.of(ListFields.EMPTY)).toList());
    }

    /** Returns what the commission has to correct, or nothing if the fields are complete. */
    Optional<String> problem() {
        boolean missingText = Stream.of(electionId, title, departments, countingRule)
                .anyMatch(text -> text == null || text.isBlank());
        if (missingText || seats == null || opensAt == null || closesAt == null) {
            return Optional.of("Compila tutti i campi.");
        }
        if (!closesAt.isAfter(opensAt)) {
            return Optional.of("La chiusura deve essere dopo l'apertura.");
        }
        if (toLists().isEmpty()) {
            return Optional.of("Inserisci almeno una lista.");
        }
        if (countingRule.equals("LIST_PLURALITY") && seats != 1) {
            return Optional.of("La regola maggioritaria assegna un solo seggio: scrivi 1 nei seggi.");
        }
        return Optional.empty();
    }

    /** @throws IllegalArgumentException if a value is not accepted by the election */
    ElectionConfig toConfig() {
        new CountingRuleRegistry().get(countingRule);
        return new ElectionConfig(electionId.strip(), title.strip(), split(departments, ","), toLists(), seats,
                opensAt.atZone(ITALY).toInstant(), closesAt.atZone(ITALY).toInstant(), countingRule);
    }

    /** Lists without a name are ignored. */
    private List<ElectoralList> toLists() {
        List<ElectoralList> result = new ArrayList<>();
        for (ListFields fields : lists) {
            if (fields.name() != null && !fields.name().isBlank()) {
                List<Candidate> candidates = new ArrayList<>();
                for (String name : split(fields.candidates(), "\n")) {
                    candidates.add(new Candidate("candidato-" + (candidates.size() + 1), name));
                }
                result.add(new ElectoralList("lista-" + (result.size() + 1), fields.name().strip(), candidates));
            }
        }
        return result;
    }

    private static List<String> split(String text, String separator) {
        return text == null ? List.of() : Arrays.stream(text.split(separator))
                .map(String::strip)
                .filter(part -> !part.isEmpty())
                .toList();
    }
}
