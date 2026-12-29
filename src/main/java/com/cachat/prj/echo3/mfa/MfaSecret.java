package com.cachat.prj.echo3.mfa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import java.io.Serializable;
import java.util.Date;

/**
 * Second facteur d'un utilisateur. Cette classe doit être déclarée dans le
 * persistence.xml des applications qui activent le MFA.
 *
 * @author scachat
 */
@Entity
@Table(name = "MfaSecret")
public class MfaSecret implements Serializable {

    /**
     * l'identifiant de l'utilisateur (sa clé primaire, sous forme de texte)
     */
    @Id
    @Column(length = 190)
    private String utilisateur;
    /**
     * le secret partagé avec le téléphone, en base 32
     */
    @Column(nullable = false, length = 64)
    private String secret;
    /**
     * la dernière période utilisée, pour refuser un code déjà utilisé
     */
    private long dernierePeriode;
    /**
     * nombre d'échecs depuis le dernier code valide
     */
    private int echecs;
    /**
     * les codes sont refusés jusqu'à cette heure (temps unix en ms)
     */
    private long bloqueJusqua;
    /**
     * la date d'activation
     */
    @Temporal(TemporalType.TIMESTAMP)
    private Date activation;

    protected MfaSecret() {
    }

    MfaSecret(String utilisateur) {
        this.utilisateur = utilisateur;
    }

    /**
     * enregistre un nouveau secret
     *
     * @param secret le secret, en base 32
     * @param periode la période du code qui a confirmé ce secret
     */
    void activer(String secret, long periode) {
        this.secret = secret;
        this.dernierePeriode = periode;
        this.echecs = 0;
        this.bloqueJusqua = 0;
        this.activation = new Date();
    }

    void succes(long periode) {
        dernierePeriode = periode;
        echecs = 0;
        bloqueJusqua = 0;
    }

    void bloquer(long bloqueJusqua) {
        this.bloqueJusqua = bloqueJusqua;
    }

    public String getUtilisateur() {
        return utilisateur;
    }

    String getSecret() {
        return secret;
    }

    long getDernierePeriode() {
        return dernierePeriode;
    }

    public int getEchecs() {
        return echecs;
    }

    public long getBloqueJusqua() {
        return bloqueJusqua;
    }

    public Date getActivation() {
        return activation;
    }
}
