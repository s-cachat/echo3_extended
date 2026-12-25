package com.cachat.prj.echo3.api;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * Liste d'adresses ou de réseaux IP (notation CIDR), séparés par des virgules.
 * Les noms de machine sont refusés.
 *
 * @author scachat
 */
final class Adresses {

    private Adresses() {
    }

    /**
     * vérifie et met en forme une liste saisie
     *
     * @param liste la liste
     * @return la liste, ou null si elle est vide
     * @throws IllegalArgumentException si une adresse n'est pas valide
     */
    static String normaliser(String liste) {
        if (liste == null || liste.isBlank()) {
            return null;
        }
        String res = String.join(",", liste.trim().split("[\\s,;]+"));
        for (String s : res.split(",")) {
            contient(s, "127.0.0.1");
        }
        return res;
    }

    /**
     * teste si une adresse est autorisée
     *
     * @param liste la liste mise en forme, null pour tout autoriser
     * @param ip l'adresse à tester
     * @return true si elle est autorisée
     */
    static boolean autorise(String liste, String ip) {
        if (liste == null) {
            return true;
        }
        for (String s : liste.split(",")) {
            if (contient(s, ip)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contient(String reseau, String ip) {
        int i = reseau.indexOf('/');
        byte[] r = octets(i < 0 ? reseau : reseau.substring(0, i));
        byte[] a = octets(ip);
        int bits = i < 0 ? r.length * 8 : Integer.parseInt(reseau.substring(i + 1));
        if (bits < 0 || bits > r.length * 8) {
            throw new IllegalArgumentException("Masque invalide");
        }
        if (r.length != a.length) {
            return false;
        }
        for (int b = 0; b < bits; b++) {
            if (((r[b / 8] ^ a[b / 8]) >> (7 - b % 8) & 1) != 0) {
                return false;
            }
        }
        return true;
    }

    private static byte[] octets(String ip) {
        int zone = ip.indexOf('%');
        String s = zone < 0 ? ip : ip.substring(0, zone);
        // seulement des adresses : getByName interrogerait le DNS pour un nom
        if (!s.matches("\\d{1,3}(\\.\\d{1,3}){3}|[0-9a-fA-F.]*:[0-9a-fA-F:.]*")) {
            throw new IllegalArgumentException("Adresse invalide");
        }
        try {
            return InetAddress.getByName(s).getAddress();
        } catch (UnknownHostException ex) {
            throw new IllegalArgumentException("Adresse invalide", ex);
        }
    }
}
