package it.poliba.openurna.verifier;

import it.poliba.openurna.core.bulletin.BulletinEntry;
import it.poliba.openurna.core.bulletin.EntryRecord;
import it.poliba.openurna.core.bulletin.EntryType;
import it.poliba.openurna.core.bulletin.PayloadEntry;
import it.poliba.openurna.core.bulletin.payload.IssuedCountPayload;
import it.poliba.openurna.core.bulletin.payload.SealPayload;
import it.poliba.openurna.core.bulletin.payload.VotePayload;
import it.poliba.openurna.core.crypto.EncryptedBallot;
import it.poliba.openurna.core.crypto.EncryptedSelection;
import it.poliba.openurna.core.crypto.VotingToken;
import it.poliba.openurna.core.election.BallotOption;
import it.poliba.openurna.core.election.ElectionPhase;
import it.poliba.openurna.core.tally.ElectionResult;
import it.poliba.openurna.verifier.CheckResult.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectionVerifierTest {

    @TempDir
    Path folder;

    private SampleElection sample;

    @BeforeEach
    void newElection() throws Exception {
        sample = new SampleElection();
    }

    private static void assertFails(VerificationCheck check, ElectionRecord election, String message) {
        CheckResult result = check.run(election);
        assertEquals(Outcome.FAILED, result.outcome(), result.message());
        assertTrue(result.message().contains(message), result.message());
    }

    private ChainCheck chain() throws Exception {
        return ChainCheck.withSignatures(sample.certificatesIn(folder));
    }

    @Test
    void correctElectionIsAccepted() throws Exception {
        ByteArrayOutputStream report = new ByteArrayOutputStream();

        Outcome outcome = ElectionVerifier.insecure().verify(sample.complete().record(),
                new PrintStream(report, true, StandardCharsets.UTF_8));

        String text = report.toString(StandardCharsets.UTF_8);
        assertEquals(Outcome.NOT_EXECUTED, outcome, text);
        assertTrue(text.contains("[OK]           Riconteggio: il risultato pubblicato coincide"), text);
        assertTrue(text.contains("[NON ESEGUITO] Firme delle voci"), text);
        assertTrue(text.contains("[OK]           Prove degli scrutatori: 2 decifrature valide"), text);
    }

    @Test
    void openElectionHasNoRecountYet() throws Exception {
        ElectionRecord election = sample.configureAndOpen().castVotes().record();

        assertEquals(Outcome.NOT_EXECUTED, new RecountCommand().run(election).outcome());
        assertEquals(Outcome.NOT_EXECUTED, ElectionVerifier.insecure().verify(election,
                new PrintStream(new ByteArrayOutputStream())));
    }

    @Test
    void changedEntryIsFound() throws Exception {
        List<EntryRecord> records = sample.configureAndOpen().castVotes().records();
        EntryRecord r = records.get(2);
        records.set(2, new EntryRecord(r.type(), r.sequence(), r.previousHash(), r.timestamp(),
                r.payloadJson().replace("\"count\":5", "\"count\":9"), r.sender(), r.senderSignature(),
                r.hash(), r.signature()));

        assertFails(chain(), ElectionRecord.of(records), "la voce 2 è stata modificata");
    }

    @Test
    void removedEntryIsFound() throws Exception {
        List<EntryRecord> records = sample.configureAndOpen().castVotes().records();
        records.remove(4);

        assertFails(chain(), ElectionRecord.of(records), "si interrompe alla voce 4");
    }

    @Test
    void skippedNumberIsFound() throws Exception {
        EntryRecord last = sample.configureAndOpen().records().getLast();
        assertChainBreaks(new EntryRecord(last.type(), last.sequence() + 1, last.previousHash(), last.timestamp(),
                last.payloadJson(), last.sender(), last.senderSignature(), last.hash(), last.signature()));
    }

    @Test
    void wrongPreviousHashIsFound() throws Exception {
        EntryRecord last = sample.configureAndOpen().records().getLast();
        assertChainBreaks(new EntryRecord(last.type(), last.sequence(), last.previousHash(), last.timestamp(),
                last.payloadJson(), last.sender(), last.senderSignature(), "a".repeat(64), last.signature()));
    }

    /** The new entry is correct and signed: only its link to the entry before it is wrong. */
    private void assertChainBreaks(EntryRecord wrongLast) throws Exception {
        List<EntryRecord> records = sample.records();
        BulletinEntry next = sample.sign(EntryType.ISSUED_COUNT, "identity-server",
                new IssuedCountPayload("demo-2026", 1, false), wrongLast);
        records.add(((PayloadEntry) next).toRecord());

        assertFails(chain(), ElectionRecord.of(records), "si interrompe alla voce 2");
        assertFails(ChainCheck.withoutSignatures(), ElectionRecord.of(records), "si interrompe alla voce 2");
    }

    @Test
    void falseSignatureIsFoundOnlyWithTheCertificates() throws Exception {
        ChainCheck chain = chain();
        sample.configureAndOpen().castVotes();
        assertEquals(Outcome.PASSED, chain.run(sample.record()).outcome());

        sample.keys.put("ballot-box-1", SampleElection.newEcKey());
        sample.addVote(BallotOption.BLANK, sample.newToken());
        assertFails(chain, sample.record(), "firma sbagliata");
        assertEquals(Outcome.PASSED, ChainCheck.withoutSignatures().run(sample.record()).outcome());
    }

    @Test
    void certificateOfAnotherComponentStopsTheVerification() throws Exception {
        SigningKeys keys = sample.configureAndOpen().certificatesIn(folder);
        Files.copy(folder.resolve("identity-server.sign.crt"), folder.resolve("commission-panel.sign.crt"),
                StandardCopyOption.REPLACE_EXISTING);

        assertThrows(VerificationStoppedException.class, () -> ElectionVerifier.withSignatures(keys)
                .verify(sample.record(), new PrintStream(new ByteArrayOutputStream())));
    }

    @Test
    void entryOfTheWrongComponentIsFound() throws Exception {
        sample.configureAndOpen().add(EntryType.ISSUED_COUNT, "ballot-box-1", new IssuedCountPayload("demo-2026", 9, false));

        assertFails(chain(), sample.record(), "che non può farlo");
    }

    @Test
    void votesOutsideTheVotingPhaseAreFound() throws Exception {
        sample.configureAndOpen().castVotes().closeAndSeal(4).addVote(BallotOption.BLANK, sample.newToken());

        assertFails(new PhaseCheck(), sample.record(), "voti pubblicati prima dell'apertura o dopo la chiusura");
    }

    @Test
    void skippedPhaseIsFound() {
        sample.configureAndOpen().changePhase(ElectionPhase.TALLYING);

        assertFails(new PhaseCheck(), sample.record(), "ordine giusto");
    }

    @Test
    void repeatedTokenIsFound() throws Exception {
        VotingToken token = sample.newToken();
        sample.configureAndOpen().addVote(BallotOption.BLANK, token).addVote(BallotOption.BLANK, token);

        assertFails(new TokenCheck(), sample.record(), "voce 3 è già stato usato");
    }

    @Test
    void falseTokenIsFound() {
        sample.configureAndOpen().addVote(BallotOption.BLANK,
                new VotingToken(new byte[VotingToken.VALUE_BYTES], new byte[VotingToken.SIGNATURE_BYTES]));

        assertFails(new TokenCheck(), sample.record(), "voce 2 non è valido");
    }

    @Test
    void moreVotesThanTokensAreFound() throws Exception {
        sample.configureAndOpen().addVote(BallotOption.BLANK, sample.newToken());

        assertFails(new CountCheck(), sample.record(), "1 voti ma solo 0 gettoni");
    }

    @Test
    void wrongNumberOfVotesAtTheClosingIsFound() throws Exception {
        assertFails(new CountCheck(), sample.configureAndOpen().castVotes().closeAndSeal(3).record(),
                "dichiarati 3 voti, ma sono 4");
    }

    @Test
    void missingFinalCountIsFound() throws Exception {
        sample.configureAndOpen().castVotes().changePhase(ElectionPhase.CLOSED)
                .add(EntryType.SEAL, "ballot-box-1", new SealPayload("demo-2026", 4));

        assertFails(new CountCheck(), sample.record(), "manca il numero finale");
    }

    @Test
    void malformedBallotIsFound() throws Exception {
        VotingToken token = sample.newToken();
        EncryptedBallot ballot = SampleElection.encrypt(BallotOption.BLANK, token);
        List<EncryptedSelection> selections = ballot.selections().subList(1, ballot.selections().size());
        sample.configureAndOpen().add(EntryType.VOTE, "ballot-box-1", new VotePayload(
                new EncryptedBallot("demo-2026", selections, ballot.sumProof()), token));

        assertFails(new BallotCheck(), sample.record(), "voce 2 non è valido");
    }

    @Test
    void ballotCopiedWithAnotherTokenIsFound() throws Exception {
        EncryptedBallot ballot = SampleElection.encrypt(BallotOption.BLANK, sample.newToken());
        sample.configureAndOpen().add(EntryType.VOTE, "ballot-box-1", new VotePayload(ballot, sample.newToken()));

        assertFails(new BallotCheck(), sample.record(), "voce 2 non è valido");
    }

    @Test
    void falseResultIsFound() throws Exception {
        ElectionResult real = SampleElection.result();
        ElectionResult changed = new ElectionResult(Map.of("lista-1", 1, "lista-2", 2), real.votesByCandidate(),
                real.blankVotes(), Map.of("lista-1", 0, "lista-2", 1), real.electedCandidates());
        sample.configureAndOpen().castVotes().closeAndSeal(4).tally(1, 2, 3).publishResult(changed);

        assertFails(new RecountCommand(), sample.record(), "diverso dal riconteggio");
    }

    @Test
    void wrongOrMissingDecryptionsAreFound() throws Exception {
        sample.configureAndOpen().castVotes().closeAndSeal(4);
        String sealHash = sample.record().seals().getFirst().hash();
        sample.tally(2);
        assertEquals(Outcome.NOT_EXECUTED, new DecryptionProofCheck().run(sample.record()).outcome());

        sample.addPartial(1, sealHash, BigInteger.TEN).publishResult(SampleElection.result());
        assertFails(new DecryptionProofCheck(), sample.record(), "1 decifrature valide, 1 sbagliate");
        assertFails(new RecountCommand(), sample.record(), "non bastano");
    }

    @Test
    void wrongDecryptionIsLeftOutIfTheOthersAreEnough() throws Exception {
        sample.configureAndOpen().castVotes().closeAndSeal(4);
        String sealHash = sample.record().seals().getFirst().hash();
        sample.tally(1, 3).addPartial(2, sealHash, BigInteger.TEN).publishResult(SampleElection.result());

        CheckResult proofs = new DecryptionProofCheck().run(sample.record());
        assertEquals(Outcome.PASSED, proofs.outcome());
        assertEquals("2 decifrature valide, 1 sbagliate", proofs.message());
        assertEquals(Outcome.PASSED, new RecountCommand().run(sample.record()).outcome());
    }

    @Test
    void repeatedDecryptionCountsOnce() throws Exception {
        sample.configureAndOpen().castVotes().closeAndSeal(4);
        String sealHash = sample.record().seals().getFirst().hash();
        sample.tally(1, 1);
        assertEquals(Outcome.NOT_EXECUTED, new DecryptionProofCheck().run(sample.record()).outcome());

        sample.addPartial(3, sealHash, SampleElection.share(3)).publishResult(SampleElection.result());
        assertEquals(Outcome.PASSED, new DecryptionProofCheck().run(sample.record()).outcome());
        assertEquals(Outcome.PASSED, new RecountCommand().run(sample.record()).outcome());
    }

    @Test
    void decryptionOfAnotherBoardIsFound() throws Exception {
        sample.complete().addPartial(2, "0".repeat(64), BigInteger.TEN);

        assertFails(new DecryptionProofCheck(), sample.record(), "bacheca diversa");
    }

    @Test
    void decryptionOfAnotherScrutineerIsFound() throws Exception {
        sample.complete().add(EntryType.PARTIAL_DECRYPTION, "scrutineer-3",
                sample.record().partialDecryptions().getFirst().payload());

        assertFails(new DecryptionProofCheck(), sample.record(), "non è dello scrutatore");
    }

    @Test
    void boardWithoutAnElectionIsRefused() {
        assertThrows(VerificationStoppedException.class, () -> ElectionRecord.of(List.of()));
    }
}
