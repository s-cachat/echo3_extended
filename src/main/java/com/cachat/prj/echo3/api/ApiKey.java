package com.cachat.prj.echo3.api;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import java.io.Serializable;
import java.util.Date;

/**
 * Clé d'API, donnée à un système externe pour qu'il accède à un service avec
 * les droits d'un utilisateur. Cette classe doit être déclarée dans le
 * persistence.xml des applications qui acceptent des clés d'API.
 *
 * @author scachat
 */
@Entity
@Table(name = "ApiKey")
public class ApiKey implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /**
     * l'identifiant public de la clé
     */
    @Column(nullable = false, unique = true, length = 64)
    private String identifiant;
    /**
     * l'empreinte SHA-256 du secret. Le secret n'est pas enregistré.
     */
    @Column(nullable = false, length = 64)
    private String empreinte;
    /**
     * le nom du système externe
     */
    @Column(nullable = false, length = 100)
    private String nom;
    /**
     * l'utilisateur dont la clé donne les droits (sa clé primaire, sous forme
     * de texte)
     */
    @Column(nullable = false, length = 190)
    private String utilisateur;
    /**
     * le service accessible avec cette clé
     */
    @Column(nullable = false, length = 50)
    private String service;
    /**
     * les adresses autorisées, séparées par des virgules, null pour toutes
     */
    @Column(length = 500)
    private String adresses;
    @Column(nullable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date creation;
    @Column(length = 190)
    private String creePar;
    @Column(nullable = false)
    @Temporal(TemporalType.TIMESTAMP)
    private Date expiration;
    /**
     * la date de révocation, null si la clé n'est pas révoquée
     */
    @Temporal(TemporalType.TIMESTAMP)
    private Date revocation;
    @Column(length = 190)
    private String revoqueePar;
    /**
     * la date du dernier accès accepté, à une minute près
     */
    @Temporal(TemporalType.TIMESTAMP)
    private Date dernierAcces;

    protected ApiKey() {
    }

    ApiKey(String identifiant, String empreinte, String nom, String utilisateur, String service, String adresses, Date expiration, String creePar) {
        this.identifiant = identifiant;
        this.empreinte = empreinte;
        this.nom = nom;
        this.utilisateur = utilisateur;
        this.service = service;
        this.adresses = adresses;
        this.creation = new Date();
        this.expiration = expiration;
        this.creePar = creePar;
    }

    void revoquer(String par) {
        revocation = new Date();
        revoqueePar = par;
    }

    public boolean isRevoquee() {
        return revocation != null;
    }

    public boolean isExpiree() {
        return !expiration.after(new Date());
    }

    public Long getId() {
        return id;
    }

    public String getIdentifiant() {
        return identifiant;
    }

    String getEmpreinte() {
        return empreinte;
    }

    public String getNom() {
        return nom;
    }

    public String getUtilisateur() {
        return utilisateur;
    }

    public String getService() {
        return service;
    }

    public String getAdresses() {
        return adresses;
    }

    public Date getCreation() {
        return creation;
    }

    public String getCreePar() {
        return creePar;
    }

    public Date getExpiration() {
        return expiration;
    }

    public Date getRevocation() {
        return revocation;
    }

    public String getRevoqueePar() {
        return revoqueePar;
    }

    public Date getDernierAcces() {
        return dernierAcces;
    }
}
