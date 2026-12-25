package com.cachat.prj.echo3.api;

import com.cachat.prj.echo3.interfaces.User;
import com.cachat.util.ACEntityManager;
import com.cachat.util.EntityManagerUtil;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Création, vérification et révocation des clés d'API. L'instance est commune à
 * toute l'application web. Tant qu'elle n'est pas configurée, toutes les clés
 * sont refusées.
 *
 * @author scachat
 */
public final class ApiKeyManager {

    /**
     * début de l'identifiant d'une clé, qui la distingue d'un nom d'utilisateur
     */
    public static final String PREFIXE = "ak_";
    /**
     * intervalle minimum entre deux enregistrements du dernier accès, en ms
     */
    private static final long INTERVALLE_ACCES = 60000L;

    private static final Logger logger = Logger.getLogger(ApiKeyManager.class.getName());
    private static final SecureRandom random = new SecureRandom();
    private static final ApiKeyManager instance = new ApiKeyManager();

    /**
     * le secret d'une nouvelle clé, qui ne pourra plus être relu
     *
     * @param identifiant l'identifiant de la clé
     * @param secret le secret
     */
    public record NouvelleCle(String identifiant, String secret) {

    }

    /**
     * le nom de l'entity manager de l'application
     */
    private String entityManagerName;
    /**
     * donne un utilisateur à partir de sa clé primaire
     */
    private Function<String, ? extends User> utilisateurs;

    private ApiKeyManager() {
    }

    public static ApiKeyManager getInstance() {
        return instance;
    }

    /**
     * configure les clés d'API, au démarrage de l'application web. La classe
     * ApiKey doit être déclarée dans le persistence.xml de l'application.
     *
     * @param entityManagerName le nom de l'entity manager
     * @param utilisateurs donne un utilisateur à partir de sa clé primaire. Doit
     * renvoyer null si son compte n'existe plus ou n'est plus actif
     */
    public synchronized void configurer(String entityManagerName, Function<String, ? extends User> utilisateurs) {
        this.entityManagerName = entityManagerName;
        this.utilisateurs = utilisateurs;
    }

    private synchronized Function<String, ? extends User> getUtilisateurs() {
        return utilisateurs;
    }

    private synchronized ACEntityManager getEntityManager() {
        if (entityManagerName == null) {
            throw new IllegalStateException("ApiKeyManager n'est pas configuré");
        }
        return EntityManagerUtil.getACEntityManager(entityManagerName);
    }

    /**
     * crée une clé
     *
     * @param user l'utilisateur dont la clé donne les droits
     * @param nom le nom du système externe
     * @param service le service accessible
     * @param adresses les adresses ou réseaux IP autorisés, séparés par des
     * virgules, vide pour tous
     * @param expiration la date d'expiration
     * @param par l'administrateur qui crée la clé
     * @return l'identifiant et le secret, à transmettre au système externe
     * @throws IllegalArgumentException si une adresse n'est pas valide
     */
    public NouvelleCle creer(User user, String nom, String service, String adresses, Date expiration, String par) {
        byte[] id = new byte[8];
        random.nextBytes(id);
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        NouvelleCle res = new NouvelleCle(PREFIXE + HexFormat.of().formatHex(id), Base64.getUrlEncoder().withoutPadding().encodeToString(secret));
        ApiKey k = new ApiKey(res.identifiant(), empreinte(res.secret()), nom, cle(user), service, Adresses.normaliser(adresses), expiration, par);
        try (ACEntityManager em = getEntityManager()) {
            em.getTransaction().begin();
            em.persist(k);
            em.getTransaction().commit();
        }
        logger.log(Level.INFO, "Clé d''API {0} créée par {1} pour l''utilisateur {2}, service {3}",
                new Object[]{k.getIdentifiant(), par, k.getUtilisateur(), service});
        return res;
    }

    /**
     * donne les clés d'un utilisateur, y compris expirées et révoquées
     *
     * @param user l'utilisateur
     * @return les clés, la plus récente en premier
     */
    public List<ApiKey> lister(User user) {
        try (ACEntityManager em = getEntityManager()) {
            return em.createQuery("select k from ApiKey k where k.utilisateur = :cle order by k.id desc", ApiKey.class)
                    .setParameter("cle", cle(user)).getResultList();
        }
    }

    /**
     * révoque une clé : elle est refusée dès la requête suivante
     *
     * @param id la clé primaire de la clé
     * @param par l'administrateur qui révoque la clé
     */
    public void revoquer(Long id, String par) {
        try (ACEntityManager em = getEntityManager()) {
            em.getTransaction().begin();
            ApiKey k = em.find(ApiKey.class, id);
            if (k != null && !k.isRevoquee()) {
                k.revoquer(par);
                logger.log(Level.INFO, "Clé d''API {0} révoquée par {1}", new Object[]{k.getIdentifiant(), par});
            }
            em.getTransaction().commit();
        }
    }

    /**
     * vérifie une clé
     *
     * @param identifiant l'identifiant reçu
     * @param secret le secret reçu
     * @param service le service demandé
     * @param ip l'adresse du système externe
     * @return l'utilisateur dont la clé donne les droits, null si l'accès est
     * refusé
     */
    public User verifier(String identifiant, String secret, String service, String ip) {
        if (!identifiant.matches(PREFIXE + "[0-9a-f]{16}")) {
            logger.log(Level.WARNING, "Clé d''API refusée depuis {0} : identifiant mal formé", ip);
            return null;
        }
        try {
            return verifierCle(identifiant, secret, service, ip);
        } catch (RuntimeException ex) {
            logger.log(Level.SEVERE, "Erreur clé d'API (ApiKey est-elle déclarée dans persistence.xml ?)", ex);
            return null;
        }
    }

    private User verifierCle(String identifiant, String secret, String service, String ip) {
        try (ACEntityManager em = getEntityManager()) {
            List<ApiKey> cles = em.createQuery("select k from ApiKey k where k.identifiant = :identifiant", ApiKey.class)
                    .setParameter("identifiant", identifiant).getResultList();
            if (cles.isEmpty()) {
                return refus(identifiant, "", ip, "inconnue");
            }
            ApiKey k = cles.get(0);
            if (!MessageDigest.isEqual(empreinte(secret).getBytes(StandardCharsets.US_ASCII), k.getEmpreinte().getBytes(StandardCharsets.US_ASCII))) {
                return refus(identifiant, k.getNom(), ip, "secret invalide");
            }
            if (k.isRevoquee()) {
                return refus(identifiant, k.getNom(), ip, "révoquée");
            }
            if (k.isExpiree()) {
                return refus(identifiant, k.getNom(), ip, "expirée");
            }
            if (!k.getService().equals(service)) {
                return refus(identifiant, k.getNom(), ip, "service non autorisé");
            }
            if (!Adresses.autorise(k.getAdresses(), ip)) {
                return refus(identifiant, k.getNom(), ip, "adresse non autorisée");
            }
            User user = getUtilisateurs().apply(k.getUtilisateur());
            if (user == null) {
                return refus(identifiant, k.getNom(), ip, "utilisateur absent ou inactif");
            }
            Date maintenant = new Date();
            em.getTransaction().begin();
            em.createQuery("update ApiKey k set k.dernierAcces = :maintenant where k.id = :id and (k.dernierAcces is null or k.dernierAcces < :limite)")
                    .setParameter("maintenant", maintenant).setParameter("id", k.getId())
                    .setParameter("limite", new Date(maintenant.getTime() - INTERVALLE_ACCES)).executeUpdate();
            em.getTransaction().commit();
            logger.log(Level.INFO, "Clé d''API {0} ({1}) acceptée depuis {2}, service {3}", new Object[]{identifiant, k.getNom(), ip, service});
            return user;
        }
    }

    private static User refus(String identifiant, String nom, String ip, String motif) {
        logger.log(Level.WARNING, "Clé d''API {0} ({1}) refusée depuis {2} : {3}", new Object[]{identifiant, nom, ip, motif});
        return null;
    }

    /**
     * Le secret est aléatoire sur 256 bits : une empreinte simple suffit, un
     * algorithme lent n'est utile que pour un mot de passe.
     */
    private static String empreinte(String secret) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String cle(User user) {
        Object id = EntityManagerUtil.getId(user);
        if (id == null) {
            throw new IllegalStateException("Utilisateur sans clé primaire");
        }
        return id.toString();
    }
}
