package com.cachat.prj.echo3.base;

import com.cachat.prj.echo3.interfaces.User;
import com.cachat.prj.echo3.mfa.MfaManager;
import com.cachat.prj.echo3.mfa.Totp;
import com.cachat.prj.echo3.ng.ButtonEx;
import com.cachat.prj.echo3.ng.ContainerEx;
import com.cachat.prj.echo3.ng.LabelEx;
import com.cachat.prj.echo3.ng.Strut;
import com.cachat.prj.echo3.ng.TextFieldEx;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import nextapp.echo.app.Alignment;
import nextapp.echo.app.Column;
import nextapp.echo.app.Extent;
import nextapp.echo.app.Row;
import nextapp.echo.app.StreamImageReference;
import nextapp.echo.app.WindowPane;
import nextapp.echo.app.event.ActionListener;

/**
 * Ecran du second facteur, affiché entre la validation du mot de passe et
 * l'ouverture de l'application : saisie du code, ou activation avec un QR code
 *
 * @author scachat
 */
class MfaPane extends MainPane {

    /**
     * les étapes possibles
     */
    enum Etape {
        /**
         * demander le code d'un second facteur déjà activé
         */
        CODE,
        /**
         * activer un second facteur
         */
        ACTIVATION,
        /**
         * remplacer ou supprimer un second facteur, après avoir saisi son code
         */
        CHANGEMENT
    }

    private static final Logger logger = Logger.getLogger(MfaPane.class.getName());
    /**
     * taille du QR code, en pixels
     */
    private static final int TAILLE_QR = 220;
    /**
     * hauteur entre les lignes, en pixels
     */
    private static final int ESPACE = 20;

    private final BaseApp app;
    /**
     * l'utilisateur dont le mot de passe est validé
     */
    private final User user;
    /**
     * le nom à afficher dans l'application d'authentification
     */
    private final String compte;
    /**
     * true si l'utilisateur a demandé à configurer son second facteur
     */
    private final boolean configurer;
    /**
     * action à faire quand l'utilisateur est authentifié
     */
    private final Runnable suite;
    private final ContainerEx cadre;
    private final Column contenu = new Column();
    private LabelEx erreur;
    private TextFieldEx code;

    /**
     * Constructeur
     *
     * @param app l'application
     * @param user l'utilisateur dont le mot de passe est validé
     * @param compte le nom à afficher dans l'application d'authentification
     * @param etape l'étape à afficher
     * @param configurer true si l'utilisateur a demandé à configurer son second
     * facteur
     * @param suite action à faire quand l'utilisateur est authentifié
     */
    MfaPane(BaseApp app, User user, String compte, Etape etape, boolean configurer, Runnable suite) {
        this.app = app;
        this.user = user;
        this.compte = compte;
        this.configurer = configurer;
        this.suite = suite;
        setStyleName("LoginWindow");
        cadre = new ContainerEx(null, 40, null, null, 420, null);
        cadre.setStyleName("LoginCE");
        cadre.add(contenu);
        add(cadre);
        switch (etape) {
            case CODE ->
                afficheCode();
            case ACTIVATION ->
                afficheActivation(false);
            case CHANGEMENT ->
                afficheActivation(true);
        }
    }

    /**
     * demande le code d'un second facteur déjà activé
     */
    private void afficheCode() {
        // les applications fixent la hauteur de LoginCE pour leur propre login
        cadre.setHeight(new Extent(270));
        entete("code");
        ActionListener valider = e -> protege(this::verifie);
        saisie(valider);
        boutons(bouton("annuler", e -> app.doLogin()), bouton("valider", valider));
    }

    /**
     * @return true si l'utilisateur est authentifié
     */
    private boolean verifie() {
        switch (MfaManager.getInstance().verifier(user, code.getText())) {
            case OK -> {
                if (configurer) {
                    // un nouvel écran : le client echo3 n'affiche pas le
                    // remplacement du champ de saisie actif
                    app.window.setContent(new MfaPane(app, user, compte, Etape.CHANGEMENT, true, suite));
                    return false;
                }
                return true;
            }
            case BLOQUE ->
                erreur("code.bloque");
            default ->
                erreur("code.invalide");
        }
        return false;
    }

    /**
     * affiche un nouveau secret, et demande un code pour le confirmer
     *
     * @param remplacer true si l'utilisateur a déjà un second facteur, et vient
     * de le prouver
     */
    private void afficheActivation(boolean remplacer) {
        final String secret = Totp.nouveauSecret();
        cadre.setHeight(new Extent(600));
        entete("activation");
        Row r = new Row();
        r.setAlignment(Alignment.ALIGN_CENTER);
        r.add(new LabelEx(new QrCode(Totp.uri(app.getMfaEmetteur(), compte, secret))));
        contenu.add(r);
        contenu.add(new Strut(1, ESPACE));
        contenu.add(libelle(app.getMfaString("activation.secret")));
        contenu.add(libelle(secret.replaceAll("(.{4})(?=.)", "$1 ")));
        contenu.add(new Strut(1, ESPACE));
        ActionListener valider = e -> protege(() -> active(secret, remplacer));
        saisie(valider);
        if (!remplacer) {
            boutons(bouton("annuler", e -> app.doLogin()), bouton("valider", valider));
        } else if (app.isMfaObligatoire()) {
            boutons(bouton("conserver", e -> suite.run()), bouton("valider", valider));
        } else {
            boutons(bouton("conserver", e -> suite.run()), bouton("desactiver", e -> protege(this::desactive)), bouton("valider", valider));
        }
    }

    /**
     * @return true si l'utilisateur est authentifié
     */
    private boolean active(String secret, boolean remplacer) {
        if (MfaManager.getInstance().activer(user, secret, code.getText(), remplacer)) {
            // les connexions automatiques accordées avant l'activation n'ont
            // pas été protégées par ce second facteur
            app.storeLoginToken(user, null);
            return true;
        }
        erreur("activation.invalide");
        return false;
    }

    /**
     * @return true si l'utilisateur est authentifié
     */
    private boolean desactive() {
        MfaManager.getInstance().supprimer(user);
        return true;
    }

    /**
     * exécute une action, en affichant un message en cas d'erreur, puis ouvre
     * l'application si l'action a authentifié l'utilisateur
     */
    private void protege(BooleanSupplier action) {
        boolean ok = false;
        try {
            ok = action.getAsBoolean();
        } catch (RuntimeException ex) {
            logger.log(Level.SEVERE, "Erreur MFA", ex);
            erreur("erreur");
        }
        if (ok) {
            suite.run();
        }
    }

    private void entete(String prefixe) {
        LabelEx titre = libelle(app.getMfaString(prefixe + ".titre"));
        contenu.add(titre);
        contenu.add(new Strut(1, ESPACE));
        erreur = new LabelEx();
        erreur.setStyleName("ErrorMsg");
        contenu.add(erreur);
        contenu.add(new Strut(1, ESPACE));
        LabelEx aide = libelle(app.getMfaString(prefixe + ".aide"));
        aide.setLineWrap(true);
        contenu.add(aide);
        contenu.add(new Strut(1, ESPACE));
    }

    private void saisie(ActionListener valider) {
        contenu.add(libelle(app.getMfaString("code.libelle")));
        code = new TextFieldEx();
        code.setStyleName("BlockEditor");
        // un espace au milieu est accepté
        code.setMaximumLength(Totp.CHIFFRES + 1);
        code.addActionListener(valider);
        contenu.add(code);
        contenu.add(new Strut(1, ESPACE));
        app.setFocusedComponent(code);
    }

    private void boutons(ButtonEx... boutons) {
        Row r = new Row();
        r.setAlignment(Alignment.ALIGN_RIGHT);
        r.setCellSpacing(new Extent(10));
        for (ButtonEx b : boutons) {
            r.add(b);
        }
        contenu.add(r);
    }

    private ButtonEx bouton(String cle, ActionListener action) {
        ButtonEx b = new ButtonEx(app.getMfaString(cle));
        b.setStyleName("Button");
        b.addActionListener(action);
        return b;
    }

    private static LabelEx libelle(String texte) {
        LabelEx l = new LabelEx(texte);
        l.setStyleName("BlockEditor");
        return l;
    }

    private void erreur(String cle) {
        erreur.setText(app.getMfaString(cle));
        code.setText("");
        app.setFocusedComponent(code);
    }

    /**
     * l'image du QR code
     */
    private static class QrCode extends StreamImageReference {

        private final String uri;
        /**
         * identifiant aléatoire, car il apparait dans l'url de l'image
         */
        private final String id = UUID.randomUUID().toString();

        QrCode(String uri) {
            this.uri = uri;
        }

        @Override
        public String getContentType() {
            return "image/png";
        }

        @Override
        public Extent getWidth() {
            return new Extent(TAILLE_QR);
        }

        @Override
        public Extent getHeight() {
            return new Extent(TAILLE_QR);
        }

        @Override
        public void render(OutputStream out) throws IOException {
            try {
                MatrixToImageWriter.writeToStream(new QRCodeWriter().encode(uri, BarcodeFormat.QR_CODE, TAILLE_QR, TAILLE_QR), "png", out);
            } catch (WriterException ex) {
                throw new IOException(ex);
            }
        }

        @Override
        public String getRenderId() {
            return id;
        }
    }

    //<editor-fold desc="Override methods" defaultstate="collapsed">
    @Override
    public void updateMenu() {
        // nop
    }

    @Override
    public void windowsUpdated() {
        // nop
    }

    @Override
    public void removeWindow(WindowPane w) {
        // nop
    }

    @Override
    public void addWindow(WindowPane w, WindowPane parent) {
        // nop
    }

    @Override
    public void clearWindows() {
        // nop
    }

    @Override
    public void toast(String message) {
        // nop
    }

    @Override
    public List<WindowPane> getWindows() {
        return Collections.emptyList();
    }
    //</editor-fold>
}
