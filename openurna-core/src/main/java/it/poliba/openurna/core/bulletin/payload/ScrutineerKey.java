package it.poliba.openurna.core.bulletin.payload;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.math.BigInteger;
import java.util.List;
import java.util.Objects;

/**
 * Public data of one scrutineer node after the distributed key generation (RF2).
 *
 * @param index           number of the scrutineer, from 1
 * @param verificationKey h_i = g^x_i, used to check the partial decryptions of this node
 * @param commitments     commitments to the coefficients of its polynomial, the constant term first
 * @param certificate     signing certificate of the node in PEM format, or null in the local tests
 *                        without certificates
 */
public record ScrutineerKey(
        int index,
        @JsonSerialize(using = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(using = BulletinJson.ElementDeserializer.class)
        BigInteger verificationKey,
        @JsonSerialize(contentUsing = BulletinJson.ElementSerializer.class)
        @JsonDeserialize(contentUsing = BulletinJson.ElementDeserializer.class)
        List<BigInteger> commitments,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        String certificate) {

    public ScrutineerKey {
        Objects.requireNonNull(verificationKey, "verificationKey");
        commitments = List.copyOf(commitments);
        if (index < 1) {
            throw new IllegalArgumentException("The scrutineers are numbered from 1");
        }
    }
}
