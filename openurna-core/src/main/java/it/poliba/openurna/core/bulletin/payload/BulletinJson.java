package it.poliba.openurna.core.bulletin.payload;

import it.poliba.openurna.core.crypto.CanonicalEncoding;
import it.poliba.openurna.core.crypto.ElGamalCiphertext;
import it.poliba.openurna.core.crypto.GroupParameters;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.math.BigInteger;
import java.util.HexFormat;

/**
 * JSON format of the contents of the bulletin board, the same for every component and
 * for the browser: cryptographic integers in lowercase hexadecimal with a fixed length,
 * bytes in Base64.
 */
public final class BulletinJson {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .addModule(new SimpleModule()
                    .addSerializer(BigInteger.class, new ExponentSerializer())
                    .addDeserializer(BigInteger.class, new ExponentDeserializer())
                    .addSerializer(ElGamalCiphertext.class, new CiphertextSerializer())
                    .addDeserializer(ElGamalCiphertext.class, new CiphertextDeserializer()))
            .build();

    private BulletinJson() {
    }

    public static byte[] write(Object payload) {
        return MAPPER.writeValueAsBytes(payload);
    }

    /** @throws tools.jackson.core.JacksonException if the JSON does not have the expected format */
    public static <T> T read(byte[] json, Class<T> type) {
        return MAPPER.readValue(json, type);
    }

    /** Like {@link #read}, but it also refuses the fields that the content does not have. */
    public static <T> T readStrict(byte[] json, Class<T> type) {
        return MAPPER.readerFor(type).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(json);
    }

    private static String toHex(BigInteger value, int bytes) {
        return HexFormat.of().formatHex(CanonicalEncoding.fixed(value, bytes));
    }

    private static BigInteger fromHex(String text, int bytes, DeserializationContext context) {
        if (text == null || !text.matches("[0-9a-f]{" + 2 * bytes + "}")) {
            return (BigInteger) context.handleWeirdStringValue(BigInteger.class, text,
                    "expected %d lowercase hexadecimal characters", 2 * bytes);
        }
        return new BigInteger(text, 16);
    }

    /** Challenges and responses of the proofs: the default for the numbers. */
    private static final class ExponentSerializer extends ValueSerializer<BigInteger> {
        @Override
        public void serialize(BigInteger value, JsonGenerator json, SerializationContext context) {
            json.writeString(toHex(value, GroupParameters.EXPONENT_BYTES));
        }
    }

    private static final class ExponentDeserializer extends ValueDeserializer<BigInteger> {
        @Override
        public BigInteger deserialize(JsonParser json, DeserializationContext context) {
            return fromHex(json.getValueAsString(), GroupParameters.EXPONENT_BYTES, context);
        }
    }

    /** Elements of the group, longer than the exponents: a field of this kind must name it. */
    static final class ElementSerializer extends ValueSerializer<BigInteger> {
        @Override
        public void serialize(BigInteger value, JsonGenerator json, SerializationContext context) {
            json.writeString(toHex(value, GroupParameters.ELEMENT_BYTES));
        }
    }

    static final class ElementDeserializer extends ValueDeserializer<BigInteger> {
        @Override
        public BigInteger deserialize(JsonParser json, DeserializationContext context) {
            return fromHex(json.getValueAsString(), GroupParameters.ELEMENT_BYTES, context);
        }
    }

    private static final class CiphertextSerializer extends ValueSerializer<ElGamalCiphertext> {
        @Override
        public void serialize(ElGamalCiphertext value, JsonGenerator json, SerializationContext context) {
            json.writeStartObject();
            json.writeStringProperty("c1", toHex(value.c1(), GroupParameters.ELEMENT_BYTES));
            json.writeStringProperty("c2", toHex(value.c2(), GroupParameters.ELEMENT_BYTES));
            json.writeEndObject();
        }
    }

    private static final class CiphertextDeserializer extends ValueDeserializer<ElGamalCiphertext> {

        private record Elements(String c1, String c2) {
        }

        @Override
        public ElGamalCiphertext deserialize(JsonParser json, DeserializationContext context) {
            Elements elements = context.readValue(json, Elements.class);
            return new ElGamalCiphertext(
                    fromHex(elements.c1(), GroupParameters.ELEMENT_BYTES, context),
                    fromHex(elements.c2(), GroupParameters.ELEMENT_BYTES, context));
        }
    }
}
