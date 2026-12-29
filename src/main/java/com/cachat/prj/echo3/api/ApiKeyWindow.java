package com.cachat.prj.echo3.api;

import com.cachat.prj.echo3.base.BaseApp;
import com.cachat.prj.echo3.interfaces.User;
import com.cachat.prj.echo3.ng.ButtonEx;
import com.cachat.prj.echo3.ng.LabelEx;
import com.cachat.prj.echo3.ng.SelectFieldEx;
import com.cachat.prj.echo3.ng.Strut;
import com.cachat.prj.echo3.ng.TextFieldEx;
import java.text.DateFormat;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import nextapp.echo.app.Column;
import nextapp.echo.app.Component;
import nextapp.echo.app.Extent;
import nextapp.echo.app.Grid;
import nextapp.echo.app.Insets;
import nextapp.echo.app.Row;
import nextapp.echo.app.WindowPane;

/**
 * Fenêtre de gestion des clés d'API d'un utilisateur. L'application doit
 * réserver son ouverture aux administrateurs.
 *
 * @author scachat
 */
public class ApiKeyWindow extends WindowPane {

    private static final Logger logger = Logger.getLogger(ApiKeyWindow.class.getName());
    /**
     * durées proposées, en mois
     */
    private static final int[] DUREES = {3, 6, 12, 24};
    /**
     * rang de la durée proposée par défaut
     */
    private static final int DUREE_DEFAUT = 2;

    private final BaseApp app;
    private final User user;
    private final String service;
    /**
     * le nom de l'administrateur, pour la traçabilité
     */
    private final String administrateur;
    private final Column contenu = new Column();
    private LabelEx message;
    private TextFieldEx nom;
    private TextFieldEx adresses;
    private SelectFieldEx duree;

    /**
     * Constructeur. La fenêtre est à ouvrir avec app.addWindow
     *
     * @param app l'application
     * @param user l'utilisateur dont les clés donnent les droits
     * @param libelle le nom à afficher pour cet utilisateur
     * @param service le service accessible avec les clés créées
     * @param administrateur le nom de l'administrateur connecté
     */
    public ApiKeyWindow(BaseApp app, User user, String libelle, String service, String administrateur) {
        super("", new Extent(900), new Extent(620));
        this.app = app;
        this.user = user;
        this.service = service;
        this.administrateur = administrateur;
        setTitle(texte("titre") + " : " + libelle);
        setStyleName("DefaultW");
        setModal(true);
        contenu.setCellSpacing(new Extent(10));
        add(contenu);
        afficheListe();
    }

    /**
     * affiche les clés et le formulaire de création
     */
    private void afficheListe() {
        contenu.removeAll();
        LabelEx aide = libelle(texte("aide"));
        aide.setLineWrap(true);
        contenu.add(aide);
        message = new LabelEx();
        message.setStyleName("ErrorMsg");
        contenu.add(message);

        Grid form = new Grid(2);
        form.setInsets(new Insets(4));
        form.add(libelle(texte("nom")));
        form.add(nom = new TextFieldEx());
        nom.setMaximumLength(100);
        nom.setWidth(new Extent(300));
        form.add(libelle(texte("adresses")));
        form.add(adresses = new TextFieldEx());
        adresses.setMaximumLength(500);
        adresses.setWidth(new Extent(300));
        form.add(libelle(texte("duree")));
        Object[] choix = new Object[DUREES.length];
        for (int i = 0; i < choix.length; i++) {
            choix[i] = DUREES[i] + " " + texte("mois");
        }
        form.add(duree = new SelectFieldEx(choix));
        duree.setSelectedIndex(DUREE_DEFAUT);
        form.add(new LabelEx());
        form.add(ligne(bouton("creer", this::creer)));
        contenu.add(form);
        contenu.add(new Strut(1, 10));
        try {
            contenu.add(liste(ApiKeyManager.getInstance().lister(user)));
        } catch (RuntimeException ex) {
            erreur(ex);
        }
    }

    private Component liste(List<ApiKey> cles) {
        if (cles.isEmpty()) {
            return libelle(texte("aucune"));
        }
        Grid g = new Grid(7);
        g.setInsets(new Insets(6));
        g.setWidth(new Extent(100, Extent.PERCENT));
        for (String c : new String[]{"col.nom", "col.identifiant", "col.adresses", "col.expiration", "col.acces", "col.etat"}) {
            g.add(libelle(texte(c)));
        }
        g.add(new LabelEx());
        for (ApiKey k : cles) {
            g.add(libelle(k.getNom()));
            g.add(libelle(k.getIdentifiant()));
            g.add(libelle(k.getAdresses() == null ? texte("toutes") : k.getAdresses().replace(",", ", ")));
            g.add(libelle(date(k.getExpiration(), false)));
            g.add(libelle(date(k.getDernierAcces(), true)));
            g.add(libelle(texte(k.isRevoquee() ? "etat.revoquee" : k.isExpiree() ? "etat.expiree" : "etat.valide")));
            g.add(k.isRevoquee() || k.isExpiree() ? new LabelEx() : revocation(k.getId()));
        }
        return g;
    }

    /**
     * le bouton de révocation, à presser deux fois
     */
    private ButtonEx revocation(Long id) {
        ButtonEx b = new ButtonEx(texte("revoquer"));
        b.setStyleName("Button");
        b.addActionListener(e -> {
            if (!texte("confirmer").equals(b.getText())) {
                b.setText(texte("confirmer"));
                return;
            }
            protege(() -> {
                ApiKeyManager.getInstance().revoquer(id, administrateur);
                afficheListe();
            });
        });
        return b;
    }

    private void creer() {
        String n = nom.getText() == null ? "" : nom.getText().trim();
        if (n.isEmpty()) {
            message.setText(texte("nom.vide"));
            return;
        }
        String ips;
        try {
            ips = Adresses.normaliser(adresses.getText());
        } catch (IllegalArgumentException ex) {
            message.setText(texte("adresses.invalide"));
            return;
        }
        Date fin = Date.from(ZonedDateTime.now().plusMonths(DUREES[Math.max(0, duree.getSelectedIndex())]).toInstant());
        afficheSecret(ApiKeyManager.getInstance().creer(user, n, service, ips, fin, administrateur));
    }

    /**
     * affiche le secret d'une nouvelle clé, une seule fois
     */
    private void afficheSecret(ApiKeyManager.NouvelleCle cle) {
        contenu.removeAll();
        LabelEx aide = libelle(texte("secret.aide"));
        aide.setLineWrap(true);
        contenu.add(aide);
        Grid g = new Grid(2);
        g.setInsets(new Insets(4));
        g.add(libelle(texte("col.identifiant")));
        g.add(copiable(cle.identifiant()));
        g.add(libelle(texte("secret")));
        g.add(copiable(cle.secret()));
        contenu.add(g);
        contenu.add(ligne(bouton("secret.copie", this::afficheListe)));
    }

    private static TextFieldEx copiable(String s) {
        TextFieldEx t = new TextFieldEx(s);
        t.setEditable(false);
        t.setWidth(new Extent(480));
        return t;
    }

    private static LabelEx libelle(String texte) {
        LabelEx l = new LabelEx(texte);
        l.setStyleName("BlockEditor");
        return l;
    }

    /**
     * met un bouton dans une ligne, pour qu'il garde sa largeur
     */
    private static Row ligne(ButtonEx b) {
        Row r = new Row();
        r.add(b);
        return r;
    }

    private ButtonEx bouton(String cle, Runnable action) {
        ButtonEx b = new ButtonEx(texte(cle));
        b.setStyleName("Button");
        b.addActionListener(e -> protege(action));
        return b;
    }

    private void protege(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            erreur(ex);
        }
    }

    private void erreur(RuntimeException ex) {
        logger.log(Level.SEVERE, "Erreur clés d'API (ApiKey est-elle déclarée dans persistence.xml ?)", ex);
        message.setText(texte("erreur"));
    }

    private String date(Date d, boolean heure) {
        if (d == null) {
            return texte("jamais");
        }
        return (heure ? DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, app.getLocale())
                : DateFormat.getDateInstance(DateFormat.SHORT, app.getLocale())).format(d);
    }

    private String texte(String cle) {
        return ResourceBundle.getBundle("com.cachat.prj.echo3.api.api", app.getLocale(), ApiKeyWindow.class.getClassLoader()).getString(cle);
    }
}
