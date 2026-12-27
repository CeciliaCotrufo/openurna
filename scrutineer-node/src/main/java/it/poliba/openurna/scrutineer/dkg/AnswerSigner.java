package it.poliba.openurna.scrutineer.dkg;

import it.poliba.openurna.core.bulletin.payload.BulletinJson;
import it.poliba.openurna.core.crypto.Signer;

/** Signs what this node answers to the commission panel, so the node cannot deny it. */
public final class AnswerSigner {

    private final Signer signer;
    private final String certificate;

    AnswerSigner(Signer signer, String certificate) {
        this.signer = signer;
        this.certificate = certificate;
    }

    /** Only for the local tests: the answers are not signed. */
    static AnswerSigner withoutCertificates() {
        return new AnswerSigner(null, null);
    }

    public SignedAnswer sign(Object payload) {
        byte[] json = BulletinJson.write(payload);
        return new SignedAnswer(json, signer == null ? null : signer.sign(json), certificate);
    }
}