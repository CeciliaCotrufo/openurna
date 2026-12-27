// Group of the ElGamal encryption: standard parameters of ElectionGuard 2.1, the same as
// GroupParameters in openurna-core. Elements have 512 bytes, exponents 32.

const P_HEX = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffb17217f7d1cf79abc9e3b39803f2f6af"
    + "40f343267298b62d8a0d175b8baafa2be7b876206debac98559552fb4afa1b10ed2eae35c138214427573b291169b825"
    + "3e96ca16224ae8c51acbda11317c387eb9ea9bc3b136603b256fa0ec7657f74b72ce87b19d6548caf5dfa6bd38303248"
    + "655fa1872f20e3a2da2d97c50f3fd5c607f4ca11fb5bfb90610d30f88fe551a2ee569d6dfc1efa157d2e23de1400b396"
    + "17460775db8990e5c943e732b479cd33cccc4e659393514c4c1a1e0bd1d6095d25669b333564a3376a9c7f8a5e148e82"
    + "074db6015cfe7aa30c480a5417350d2c955d5179b1e17b9dae313cdb6c606cb1078f735d1b2db31b5f50b5185064c18b"
    + "4d162db3b365853d7598a1951ae273ee5570b6c68f96983496d4e6d330af889b44a02554731cdc8ea17293d1228a4ef9"
    + "8d6f5177fbcf0755268a5c1f9538b98261affd446b1ca3cf5e9222b88c66d3c5422183edc99421090bbb16faf3d949f2"
    + "36e02b20cee886b905c128d53d0bd2f9621363196af503020060e49908391a0c57339ba2beba7d052ac5b61cc4e9207c"
    + "ef2f0ce2d7373958d762265890445744fb5f2da4b751005892d356890defe9cad9b9d4b713e06162a2d8fdd0df2fd608"
    + "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff";

export const P = BigInt("0x" + P_HEX);
export const Q = 2n ** 256n - 189n;
export const G = power(2n, (P - 1n) / Q);

export const ELEMENT_BYTES = 512;
export const EXPONENT_BYTES = 32;

/** base^exponent mod p, with the exponent not negative. */
export function power(base, exponent) {
    let result = 1n;
    let square = base;
    for (let e = exponent; e > 0n; e >>= 1n) {
        if (e & 1n) {
            result = result * square % P;
        }
        square = square * square % P;
    }
    return result;
}

/** Remainder that is never negative, unlike the % operator. */
export function mod(value, modulus) {
    const remainder = value % modulus;
    return remainder < 0n ? remainder + modulus : remainder;
}

export function isInSubgroup(element) {
    return element > 0n && element < P && power(element, Q) === 1n;
}

/** Secret random number in [1, q). */
export function randomExponent() {
    while (true) {
        const value = BigInt("0x" + bytesToHex(crypto.getRandomValues(new Uint8Array(EXPONENT_BYTES))));
        if (value > 0n && value < Q) {
            return value;
        }
    }
}

/** Lowercase hexadecimal with a fixed length, as in the JSON of the bulletin board. */
export function toHex(value, bytes) {
    return value.toString(16).padStart(2 * bytes, "0");
}

export function bytesToHex(bytes) {
    return Array.from(bytes, byte => byte.toString(16).padStart(2, "0")).join("");
}