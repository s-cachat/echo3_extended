package com.cachat.prj.echo3.mfa;

import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Codes à usage unique basés sur le temps (RFC 6238), avec les paramètres
 * compris par FreeOTP et les applications équivalentes : HMAC-SHA1, 6 chiffres,
 * période de 30 secondes
 *
 * @author scachat
 */
public final class Totp {

    /**
     * durée de validité d'un code, en secondes
     */
    public static final int PERIODE = 30;
    /**
     * nombre de chiffres d'un code
     */
    public static final int CHIFFRES = 6;
    /**
     * nombre de périodes acceptées avant et après la période courante, pour
     * tolérer un décalage d'horloge
     */
    private static final int TOLERANCE = 1;
    /**
     * taille du secret, en octets (160 bits, recommandation de la RFC 4226)
     */
    private static final int TAILLE_SECRET = 20;
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {
    }

    /**
     * génère un nouveau secret
     *
     * @return le secret, en base 32
     */
    public static String nouveauSecret() {
        byte[] secret = new byte[TAILLE_SECRET];
        RANDOM.nextBytes(secret);
        return encode(secret);
    }

    /**
     * cherche la période correspondant à un code
     *
     * @param secret le secret, en base 32
     * @param code le code saisi (les espaces sont ignorés)
     * @param maintenant l'heure courante, en ms
     * @param dernierePeriode la dernière période déjà utilisée : cette période
     * et les précédentes sont refusées
     * @return la période du code, ou -1 si le code n'est pas valide
     */
    public static long periode(String secret, String code, long maintenant, long dernierePeriode) {
        String saisi = code == null ? "" : code.replaceAll("\\s", "");
        if (!saisi.matches("[0-9]{" + CHIFFRES + "}")) {
            return -1;
        }
        long courante = maintenant / 1000 / PERIODE;
        for (long p = courante - TOLERANCE; p <= courante + TOLERANCE; p++) {
            if (p > dernierePeriode && code(secret, p).equals(saisi)) {
                return p;
            }
        }
        return -1;
    }

    /**
     * calcule un code
     *
     * @param secret le secret, en base 32
     * @param periode le numéro de la période (temps unix / 30 s)
     * @return le code
     */
    public static String code(String secret, long periode) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(decode(secret), "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(periode).array());
            int valeur = ByteBuffer.wrap(h).getInt(h[h.length - 1] & 0xf) & 0x7fffffff;
            return String.format("%0" + CHIFFRES + "d", valeur % 1000000);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * donne l'URI à présenter en QR code
     *
     * @param emetteur le nom de l'application
     * @param compte l'identifiant de l'utilisateur
     * @param secret le secret, en base 32
     * @return l'URI otpauth
     */
    public static String uri(String emetteur, String compte, String secret) {
        // le « : » sépare l'émetteur du compte dans le libellé
        String e = encodeUri(emetteur.replace(':', ' '));
        return "otpauth://totp/" + e + ":" + encodeUri(compte.replace(':', ' '))
                + "?secret=" + secret + "&issuer=" + e
                + "&algorithm=SHA1&digits=" + CHIFFRES + "&period=" + PERIODE;
    }

    private static String encodeUri(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String encode(byte[] data) {
        StringBuilder sb = new StringBuilder();
        int tampon = 0;
        int bits = 0;
        for (byte b : data) {
            tampon = (tampon << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                sb.append(BASE32.charAt((tampon >> bits) & 31));
            }
        }
        if (bits > 0) {
            sb.append(BASE32.charAt((tampon << (5 - bits)) & 31));
        }
        return sb.toString();
    }

    private static byte[] decode(String s) {
        ByteBuffer res = ByteBuffer.allocate(s.length() * 5 / 8);
        int tampon = 0;
        int bits = 0;
        for (char c : s.toCharArray()) {
            int v = BASE32.indexOf(c);
            if (v < 0) {
                throw new IllegalArgumentException("Secret invalide");
            }
            tampon = (tampon << 5) | v;
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                res.put((byte) (tampon >> bits));
            }
        }
        return res.array();
    }
}
