package com.cachat.prj.echo3.mfa;

import com.cachat.prj.echo3.interfaces.User;
import com.cachat.util.ACEntityManager;
import com.cachat.util.EntityManagerUtil;

/**
 * Enregistrement et vérification des seconds facteurs. Comme le
 * SecurityManager, l'instance est commune à toute l'application web : elle est
 * configurée par les setters de BaseApp, et sert aussi aux servlets.
 *
 * @author scachat
 */
public final class MfaManager {

    /**
     * résultat de la vérification d'un code
     */
    public enum Resultat {
        OK, INVALIDE, BLOQUE
    }

    /**
     * nombre d'échecs successifs avant blocage
     */
    private static final int MAX_ECHECS = 5;
    /**
     * durée du premier blocage, doublée à chaque blocage suivant
     */
    private static final long BLOCAGE_MIN = 5 * 60000L;
    /**
     * durée maximale d'un blocage
     */
    private static final long BLOCAGE_MAX = 60 * 60000L;

    private static final MfaManager instance = new MfaManager();

    /**
     * le nom de l'entity manager de l'application
     */
    private volatile String entityManagerName;
    private volatile boolean possible;
    private volatile boolean obligatoire;

    private MfaManager() {
    }

    public static MfaManager getInstance() {
        return instance;
    }

    /**
     * configure le MFA pour cette application web
     *
     * @param entityManagerName le nom de l'entity manager
     * @param possible true si le MFA est proposé aux utilisateurs
     * @param obligatoire true si le MFA est exigé pour tous (implique possible)
     */
    public void configurer(String entityManagerName, boolean possible, boolean obligatoire) {
        this.entityManagerName = entityManagerName;
        this.obligatoire = obligatoire;
        this.possible = possible || obligatoire;
    }

    /**
     * teste si l'utilisateur a activé un second facteur
     *
     * @param user l'utilisateur
     * @return true si un code lui est demandé à la connexion
     */
    public boolean isActif(User user) {
        if (!possible) {
            return false;
        }
        try (ACEntityManager em = EntityManagerUtil.getACEntityManager(entityManagerName)) {
            return em.find(MfaSecret.class, cle(user)) != null;
        }
    }

    /**
     * teste si le mot de passe suffit pour authentifier cet utilisateur là où
     * aucun code ne peut être demandé (servlets)
     *
     * @param user l'utilisateur
     * @return false si un second facteur est nécessaire
     */
    public boolean isMotDePasseSuffisant(User user) {
        return !possible || (!obligatoire && !isActif(user));
    }

    /**
     * vérifie un code. Un code valide ne peut servir qu'une fois.
     *
     * @param user l'utilisateur
     * @param code le code saisi
     * @return le résultat
     */
    public Resultat verifier(User user, String code) {
        try (ACEntityManager em = EntityManagerUtil.getACEntityManager(entityManagerName)) {
            em.getTransaction().begin();
            String cle = cle(user);
            long maintenant = System.currentTimeMillis();
            // On compte l'essai avant de vérifier le code. Cette mise à jour
            // verrouille la ligne jusqu'au commit : des essais simultanés ne
            // peuvent ni utiliser le même code, ni contourner le blocage.
            int nb = em.createQuery("update MfaSecret m set m.echecs = m.echecs + 1 where m.utilisateur = :cle and m.bloqueJusqua <= :maintenant")
                    .setParameter("cle", cle).setParameter("maintenant", maintenant).executeUpdate();
            MfaSecret s = em.find(MfaSecret.class, cle);
            if (s == null) {
                return Resultat.INVALIDE;
            }
            if (nb == 0) {
                return Resultat.BLOQUE;
            }
            Resultat res;
            long periode = Totp.periode(s.getSecret(), code, maintenant, s.getDernierePeriode());
            if (periode >= 0) {
                s.succes(periode);
                res = Resultat.OK;
            } else if (s.getEchecs() % MAX_ECHECS == 0) {
                s.bloquer(maintenant + dureeBlocage(s.getEchecs()));
                res = Resultat.BLOQUE;
            } else {
                res = Resultat.INVALIDE;
            }
            em.getTransaction().commit();
            return res;
        }
    }

    /**
     * donne la durée d'un blocage
     *
     * @param echecs le nombre d'échecs successifs
     * @return la durée, en ms
     */
    static long dureeBlocage(int echecs) {
        int rang = Math.min(echecs / MAX_ECHECS - 1, 10);
        return Math.min(BLOCAGE_MIN << rang, BLOCAGE_MAX);
    }

    /**
     * active le second facteur d'un utilisateur, ou change son secret
     *
     * @param user l'utilisateur
     * @param secret le nouveau secret
     * @param code le code saisi, qui prouve que le téléphone connait le secret
     * @param remplacer true pour accepter de remplacer un secret existant
     * @return true si le secret a été enregistré
     */
    public boolean activer(User user, String secret, String code, boolean remplacer) {
        long periode = Totp.periode(secret, code, System.currentTimeMillis(), -1);
        if (periode < 0) {
            return false;
        }
        try (ACEntityManager em = EntityManagerUtil.getACEntityManager(entityManagerName)) {
            em.getTransaction().begin();
            String cle = cle(user);
            MfaSecret s = em.find(MfaSecret.class, cle);
            if (s != null && !remplacer) {
                // activé entre temps depuis une autre session
                return false;
            }
            boolean nouveau = s == null;
            if (nouveau) {
                s = new MfaSecret(cle);
            }
            s.activer(secret, periode);
            if (nouveau) {
                em.persist(s);
            }
            em.getTransaction().commit();
            return true;
        }
    }

    /**
     * supprime le second facteur d'un utilisateur
     *
     * @param user l'utilisateur
     */
    public void supprimer(User user) {
        try (ACEntityManager em = EntityManagerUtil.getACEntityManager(entityManagerName)) {
            em.getTransaction().begin();
            MfaSecret s = em.find(MfaSecret.class, cle(user));
            if (s != null) {
                em.remove(s);
            }
            em.getTransaction().commit();
        }
    }

    /**
     * donne la clé d'un utilisateur. On n'utilise pas l'identifiant saisi : sa
     * casse peut varier d'une connexion à l'autre.
     */
    private static String cle(User user) {
        Object id = EntityManagerUtil.getId(user);
        if (id == null) {
            throw new IllegalStateException("Utilisateur sans clé primaire");
        }
        return id.toString();
    }
}
