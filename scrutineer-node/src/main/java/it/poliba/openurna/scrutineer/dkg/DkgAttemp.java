package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.payload.DkgMessage;
import it.poliba.openurna.core.bulletin.payload.DkgPublicPayload;
import it.poliba.openurna.core.crypto.KeyGeneration;
import it.poliba.openurna.core.crypto.SecretPolynomial;
import org.springframework.http.HttpStatus;

import java.math.BigInteger;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * One run of the key generation (Pedersen) on this node. The node sends to each of the others a
 * share of its own secret and checks the shares that it receives. One wrong message stops
 * everything: the panel can then start another attempt, with new secrets.
 */
final class DkgAttempt {

    private static final long RETRY_MILLIS = 500;

    private final DkgRequest request;
    private final int index;
    private final List<OtherNode> others;
    private final long deadline;

    private final SecretPolynomial polynomial;
    private final Map<Integer, DkgMessage> messages = new ConcurrentHashMap<>();
    private final CompletableFuture<Void> allReceived = new CompletableFuture<>();

    private volatile DkgStatus status = DkgStatus.RUNNING;

    DkgAttempt(DkgRequest request, int index, List<OtherNode> others, Duration timeout) {
        this.request = request;
        this.index = index;
        this.others = others;
        this.deadline = System.nanoTime() + timeout.toNanos();
        this.polynomial = SecretPolynomial.random(request.threshold());
        accept(messageFor(index));
    }

    boolean isFor(String electionId) {
        return request.electionId().equals(electionId);
    }

    boolean hasId(String attemptId) {
        return request.attemptId().equals(attemptId);
    }

    DkgStatus status() {
        return status;
    }

    void finish(DkgStatus result) {
        status = result;
    }

    /**
     * Checks a message of another node and keeps it.
     *
     * @throws DkgException if it is wrong: this attempt has failed
     */
    void receive(DkgMessage message) {
        int sender = message.scrutineerIndex();
        if (others.stream().noneMatch(node -> node.index() == sender)) {
            throw new DkgException(HttpStatus.BAD_REQUEST, "Unknown scrutineer: " + sender);
        }
        if (!isValid(message)) {
            DkgException error = new DkgException(HttpStatus.BAD_REQUEST, "Wrong message from scrutineer " + sender);
            allReceived.completeExceptionally(error);
            throw error;
        }
        accept(message);
    }

    /** Works until every node has our share and we have the shares of every node. */
    KeyShare run() throws InterruptedException {
        for (OtherNode node : others) {
            DkgMessage message = messageFor(node.index());
            while (!allReceived.isCompletedExceptionally() && !node.deliver(message)) {
                if (remainingNanos() <= 0) {
                    throw timeout();
                }
                Thread.sleep(RETRY_MILLIS);
            }
        }
        try {
            allReceived.get(remainingNanos(), TimeUnit.NANOSECONDS);
        } catch (ExecutionException e) {
            throw (DkgException) e.getCause();
        } catch (TimeoutException e) {
            throw timeout();
        }
        return result();
    }

    private KeyShare result() {
        List<List<BigInteger>> commitments = messages.values().stream().map(DkgMessage::commitments).toList();
        BigInteger secretShare = KeyGeneration.secretShare(messages.values().stream().map(DkgMessage::share).toList());
        return new KeyShare(new DkgPublicPayload(request.electionId(), request.threshold(), index,
                KeyGeneration.electionKey(commitments), KeyGeneration.verificationKey(index, commitments),
                messages.get(index).commitments()), secretShare);
    }

    /** The first message of a node is the good one: if it is sent again nothing changes. */
    private void accept(DkgMessage message) {
        messages.putIfAbsent(message.scrutineerIndex(), message);
        if (messages.size() == others.size() + 1) {
            allReceived.complete(null);
        }
    }

    private boolean isValid(DkgMessage message) {
        return isFor(message.electionId())
                && KeyGeneration.areValidCommitments(message.commitments(), request.threshold())
                && KeyGeneration.isValidProof(message.proof(), message.electionId(), message.attemptId(),
                message.scrutineerIndex(), message.commitments())
                && KeyGeneration.isValidShare(message.share(), index, message.commitments());
    }

    private DkgMessage messageFor(int receiver) {
        return new DkgMessage(request.electionId(), request.attemptId(), index, polynomial.commitments(),
                polynomial.prove(request.electionId(), request.attemptId(), index), polynomial.shareFor(receiver));
    }

    private static DkgException timeout() {
        return new DkgException(HttpStatus.GATEWAY_TIMEOUT, "Some scrutineers did not answer in time");
    }

    private long remainingNanos() {
        return deadline - System.nanoTime();
    }
}