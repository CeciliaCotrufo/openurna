package it.poliba.openurna.core.crypto;

import java.math.BigInteger;

public final class GroupParameters {
    public static final int ELEMENT_BYTES = 512;

    public static final int EXPONENT_BYTES = 32;

    public static boolean isElementInRange(BigInteger x){
        return x.signum() > 0 && x.compareTo(P) < 0;
    }

    public static boolean isExponent(BigInteger x) {
        return x.signum() >= 0 && x.compareTo(Q) < 0;
    }

    public static boolean isInSubgroup(BigInteger x){
        return isElementInRange(x) && x.modPow(Q, P).equals(BigInteger.ONE);
    }

    public static BigInteger hex(String value) {
        return new BigInteger(value.replaceAll("\\s", "").replaceFirst("^0[xX]]", ""), 16);
    }

    public static final BigInteger P = hex("FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF\n" +
            "B17217F7 D1CF79AB C9E3B398 03F2F6AF 40F34326 7298B62D 8A0D175B 8BAAFA2B\n" +
            "E7B87620 6DEBAC98 559552FB 4AFA1B10 ED2EAE35 C1382144 27573B29 1169B825\n" +
            "3E96CA16 224AE8C5 1ACBDA11 317C387E B9EA9BC3 B136603B 256FA0EC 7657F74B\n" +
            "72CE87B1 9D6548CA F5DFA6BD 38303248 655FA187 2F20E3A2 DA2D97C5 0F3FD5C6\n" +
            "07F4CA11 FB5BFB90 610D30F8 8FE551A2 EE569D6D FC1EFA15 7D2E23DE 1400B396\n" +
            "17460775 DB8990E5 C943E732 B479CD33 CCCC4E65 9393514C 4C1A1E0B D1D6095D\n" +
            "25669B33 3564A337 6A9C7F8A 5E148E82 074DB601 5CFE7AA3 0C480A54 17350D2C\n" +
            "955D5179 B1E17B9D AE313CDB 6C606CB1 078F735D 1B2DB31B 5F50B518 5064C18B\n" +
            "4D162DB3 B365853D 7598A195 1AE273EE 5570B6C6 8F969834 96D4E6D3 30AF889B\n" +
            "44A02554 731CDC8E A17293D1 228A4EF9 8D6F5177 FBCF0755 268A5C1F 9538B982\n" +
            "61AFFD44 6B1CA3CF 5E9222B8 8C66D3C5 422183ED C9942109 0BBB16FA F3D949F2\n" +
            "36E02B20 CEE886B9 05C128D5 3D0BD2F9 62136319 6AF50302 0060E499 08391A0C\n" +
            "57339BA2 BEBA7D05 2AC5B61C C4E9207C EF2F0CE2 D7373958 D7622658 90445744\n" +
            "FB5F2DA4 B7510058 92D35689 0DEFE9CA D9B9D4B7 13E06162 A2D8FDD0 DF2FD608\n" +
            "FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF FFFFFFFF");

    public static final BigInteger Q = BigInteger.TWO.pow(256).subtract(BigInteger.valueOf(189));

    public static final BigInteger R = P.subtract(BigInteger.ONE).divide(Q);

    public static final BigInteger G = BigInteger.TWO.modPow(R, P);

    private GroupParameters(){
    }


}
