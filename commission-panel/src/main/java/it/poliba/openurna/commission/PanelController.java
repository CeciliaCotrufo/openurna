package it.poliba.openurna.commission;

import it.poliba.openurna.commission.nodes.DkgStatus;
import it.poliba.openurna.commission.nodes.KeyGenerationService;
import it.poliba.openurna.commission.nodes.NodeException;
import it.poliba.openurna.commission.nodes.NodeStatus;
import it.poliba.openurna.commission.nodes.SealStatus;
import it.poliba.openurna.commission.tally.TallyException;
import it.poliba.openurna.commission.tally.TallyService;
import it.poliba.openurna.core.bulletin.client.BulletinBoardException;
import it.poliba.openurna.core.election.Election;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Pages of the commission panel (Controller role of MVC).
 */
@Controller
public class PanelController {

    private static final Logger LOG = LoggerFactory.getLogger(PanelController.class);

    private final ElectionPanelService service;
    private final TallyService tally;

    public PanelController(ElectionPanelService service, TallyService tally) {
        this.service = service;
        this.tally = tally;
    }

    @GetMapping("/")
    String panel(Model model, HttpServletResponse response) {
        Election election = service.current();
        boolean published = service.isPublished();
        model.addAttribute("phase", election.phase().name());
        model.addAttribute("published", published);
        if (election.config() != null) {
            model.addAttribute("election", ElectionForm.from(election.config()));
            model.addAttribute("optionCount", election.config().options().size());
            try {
                addPhaseDetails(election, published, model, response);
            } catch (TallyException e) {
                model.addAttribute("problem", e.getMessage());
            }
        }
        return "panel";
    }

    /** What the commission has to know in the current phase. */
    private void addPhaseDetails(Election election, boolean published, Model model, HttpServletResponse response) {
        String electionId = election.config().electionId();
        switch (election.phase()) {
            case CONFIGURING -> {
                if (!published) {
                    addKeyGeneration(electionId, model, response);
                }
            }
            case OPEN -> {
            }
            case CLOSED -> addSealConfirmations(electionId, model, response);
            case TALLYING -> addDecryptions(electionId, model, response);
            case PUBLISHED -> service.result(electionId).ifPresent(result -> {
                model.addAttribute("results", ResultRow.of(election.config(), result));
                model.addAttribute("blankVotes", result.blankVotes());
            });
        }
    }

    /** While the nodes are working the browser reloads the page by itself. */
    private void addKeyGeneration(String electionId, Model model, HttpServletResponse response) {
        List<NodeStatus<DkgStatus>> nodes = service.keyGenerationStatus(electionId);
        model.addAttribute("nodes", nodes);
        model.addAttribute("canCreateKey", KeyGenerationService.canStart(nodes));
        model.addAttribute("keyReady", KeyGenerationService.isReady(nodes));
        if (KeyGenerationService.isRunning(nodes)) {
            response.setHeader("Refresh", "3");
        }
    }

    private void addSealConfirmations(String electionId, Model model, HttpServletResponse response) {
        boolean canStart = false;
        List<NodeStatus<SealStatus>> nodes = tally.sealStatus(electionId).orElse(null);
        if (nodes != null) {
            model.addAttribute("nodes", nodes);
            canStart = tally.confirmations(electionId, nodes).allowTally();
        }
        model.addAttribute("canStartTally", canStart);
        reloadUnless(canStart, response);
    }

    private void addDecryptions(String electionId, Model model, HttpServletResponse response) {
        boolean canCount = tally.canCount(electionId);
        model.addAttribute("nodes", tally.decryptionStatus(electionId));
        model.addAttribute("canCount", canCount);
        reloadUnless(canCount, response);
    }

    /** The page waits for others: it is reloaded until the button appears. */
    private static void reloadUnless(boolean ready, HttpServletResponse response) {
        if (!ready) {
            response.setHeader("Refresh", "5");
        }
    }

    @GetMapping("/configuration")
    String configuration(Model model) {
        if (service.isPublished()) {
            return "redirect:/";
        }
        Election election = service.current();
        model.addAttribute("form",
                election.config() == null ? ElectionForm.empty() : ElectionForm.from(election.config()));
        return "configuration";
    }

    /** The "add a list" button: shows the same page with one more list. */
    @PostMapping(path = "/configuration", params = "addList")
    String addList(@ModelAttribute("form") ElectionForm form, BindingResult binding, Model model) {
        if (binding.hasErrors()) {
            return unreadable(model);
        }
        model.addAttribute("form", form.withAnotherList());
        return "configuration";
    }

    @PostMapping("/configuration")
    String configure(@ModelAttribute("form") ElectionForm form, BindingResult binding, Model model) {
        if (binding.hasErrors()) {
            return unreadable(model);
        }
        String problem = form.problem().orElse(null);
        if (problem == null) {
            try {
                service.configure(form.toConfig());
                return "redirect:/";
            } catch (IllegalArgumentException e) {
                problem = "Configurazione non valida: " + e.getMessage();
            }
        }
        model.addAttribute("problem", problem);
        return "configuration";
    }

    /** With a number or a date that cannot be read Spring does not create the form at all. */
    private static String unreadable(Model model) {
        model.addAttribute("form", ElectionForm.empty());
        model.addAttribute("problem", "Un numero o una data non è valido: compila di nuovo la pagina.");
        return "configuration";
    }

    @PostMapping("/key")
    String createKey() {
        service.startKeyGeneration();
        return "redirect:/";
    }

    @PostMapping("/configuration/publish")
    String publishConfig() {
        service.publishConfig();
        return "redirect:/";
    }

    @PostMapping("/open")
    String open() {
        service.open();
        return "redirect:/";
    }

    @PostMapping("/close")
    String close() {
        service.close();
        return "redirect:/";
    }

    @PostMapping("/tally")
    String startTally() {
        service.startTally();
        return "redirect:/";
    }

    @PostMapping("/results")
    String publishResults() {
        service.publishResults();
        return "redirect:/";
    }

    /** The board is down: every page depends on it, so there is nowhere to go back to. */
    @ExceptionHandler(BulletinBoardException.class)
    Object boardFailed(BulletinBoardException e, RedirectAttributes attributes) {
        LOG.warn(e.getMessage());
        if (e.isRefused()) {
            attributes.addFlashAttribute("problem", "La bacheca ha rifiutato l'operazione.");
            return "redirect:/";
        }
        return new ModelAndView("error/503", HttpStatus.SERVICE_UNAVAILABLE);
    }

    /** The identity server is down, or it does not know an election with this id. */
    @ExceptionHandler(RestClientException.class)
    String tokenKeyMissing(RestClientException e, RedirectAttributes attributes) {
        LOG.warn("Token key not available: {}", e.getMessage());
        attributes.addFlashAttribute("problem", "Il server identità non ha dato la chiave dei gettoni. "
                + "Controlla l'identificativo dell'elezione e riprova.");
        return "redirect:/";
    }

    @ExceptionHandler({NodeException.class, TallyException.class})
    String nodesFailed(RuntimeException e, RedirectAttributes attributes) {
        LOG.warn(e.getMessage(), e.getCause());
        attributes.addFlashAttribute("problem", e.getMessage());
        return "redirect:/";
    }

    /** For example a page left open while another member changed the phase. */
    @ExceptionHandler(IllegalStateException.class)
    String notAllowed(RedirectAttributes attributes) {
        attributes.addFlashAttribute("problem", "Operazione non consentita nella fase attuale.");
        return "redirect:/";
    }
}
