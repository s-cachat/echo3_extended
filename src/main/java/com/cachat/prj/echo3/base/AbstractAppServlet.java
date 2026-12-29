package com.cachat.prj.echo3.base;

import com.cachat.prj.echo3.api.ApiKeyManager;
import com.cachat.prj.echo3.interfaces.User;
import com.cachat.prj.echo3.mfa.MfaManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Base64;
import java.util.logging.Logger;
import jakarta.servlet.GenericServlet;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Servlet, avec récupération de l'identité de l'utilisateur. Cette identité
 * sera stockée dans l'attribut user de l'objet requete. L'application sera dans
 * l'attribut app de la requete. Si aucune identité n'est trouvée, une erreur
 * 401 est renvoyée. L'authentification se fait soit sur des paramètres d'url
 * (username et pass), soit en authentification http basic. Les
 * servlets qui redéfinissent getServiceApi acceptent aussi les clés d'API.
 *
 * @author scachat
 */
public abstract class AbstractAppServlet extends HttpServlet {

    private static final Logger logger = Logger.getLogger(AbstractAppServlet.class.getName());
    /**
     * Prefix to use for <code>UserInstanceContainer</code>
     * <code>HttpSession</code> keys.
     */
    private static final String USER_INSTANCE_CONTAINER_SESSION_KEY_PREFIX = "EchoUserInstanceContainer";

    static String getUserInstanceContainerSessionKey(GenericServlet servlet) {
        return USER_INSTANCE_CONTAINER_SESSION_KEY_PREFIX + ":" + servlet.getServletName();
    }
    /**
     * La session
     */
    private final static ThreadLocal<HttpSession> session = new ThreadLocal<>();
    /**
     * La session
     */
    private final static ThreadLocal<BaseApp> app = new ThreadLocal<>();

    /**
     * donne l'application courante
     *
     * @return l'application
     */
    public static BaseApp getCurrentApp() {
        return app.get();

    }

    /**
     * fonction d'authentification annexe
     *
     * @param req la requete http
     * @param res la reponse http
     * @return un utilisateur si des paramètres spécifiques ont permis l'accès à
     * cette ressource, null si l'accès n'est pas autorisé via cette fonction
     * @throws IOException en cas d'erreur d'entrée/sortie
     * @throws ServletException en cas d'erreur autre
     */
    protected User auxAuthenticate(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        return null;
    }

    /**
     * intercepte la requete pour extraire l'utilisateur
     *
     * @param req la requete http
     * @param res la reponse http
     * @throws IOException en cas d'erreur io
     * @throws ServletException en cas d'erreur autre, encapsulée dans une
     * ServletException
     */
    @Override
    public void service(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        String service = getServiceApi();
        String[] cle = service == null ? null : lireCle(req.getHeader("Authorization"));
        if (cle != null) {
            serviceAvecCle(cle, service, req, res);
            return;
        }
        try {
            BaseApp app = (BaseApp) req.getSession().getAttribute(getAppName());
            req.setAttribute("app", app);
            User user = app == null ? null : app.getUser();
            session.set(req.getSession());
            this.app.set(app);
            if (user == null) {
                user = auxAuthenticate(req, res);
            }
            if (user == null) {
                String name = req.getParameter("username");
                String pass = req.getParameter("pass");
                if (name != null && pass != null) {
                    user = validLogin(name, pass);
                } else {
                    String auth = req.getHeader("Authorization");
                    if (auth != null) {
                        if (auth.toUpperCase().startsWith("BASIC ")) {
                            try {
                                String userpassEncoded = auth.substring(6);
                                com.cachat.util.Base64.decode(userpassEncoded);
                                String userpassDecoded = new String(com.cachat.util.Base64.decode(userpassEncoded));
                                int ti = userpassDecoded.indexOf(":");
                                if (ti > 0) {
                                    name = userpassDecoded.substring(0, ti);
                                    pass = userpassDecoded.substring(ti + 1);
                                    user = validLogin(name, pass);
                                }
                            } catch (ParseException ex) {
                                throw new ServletException(ex);
                            }
                        }
                    } else {
                        res.setHeader("WWW-Authenticate", "BASIC realm=\"trafx\"");
                        res.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                        return;
                    }
                }
                if (user != null && !isMotDePasseSuffisant(user)) {
                    logger.warning("Mot de passe seul refusé : second facteur nécessaire");
                    user = null;
                }
            }
            req.getSession().setAttribute("user", user);
            req.setAttribute("user", user);
            if (user == null) {
                res.sendError(401, "Non connecté");
                return;
            }

            super.service(req, res);
        } finally {
            session.set(null);
            app.set(null);
        }
    }

    /**
     * traite une requete authentifiée par une clé d'API. Aucune session n'est
     * créée : la clé est vérifiée à chaque requete, et ne donne pas accès à
     * l'application.
     */
    private void serviceAvecCle(String[] cle, String service, HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        if (!req.isSecure() && !"https".equalsIgnoreCase(req.getHeader("X-Forwarded-Proto"))) {
            logger.warning("Clé d'API refusée depuis " + req.getRemoteAddr() + " : connexion sans HTTPS");
            res.sendError(HttpServletResponse.SC_FORBIDDEN, "HTTPS obligatoire");
            return;
        }
        User user = ApiKeyManager.getInstance().verifier(cle[0], cle[1], service, req.getRemoteAddr());
        if (user == null) {
            res.setHeader("WWW-Authenticate", "BASIC realm=\"trafx\"");
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Clé refusée");
            return;
        }
        req.setAttribute("user", user);
        super.service(req, res);
    }

    /**
     * lit une clé d'API : soit "Basic" (identifiant et secret à la place du nom
     * et du mot de passe), soit "Bearer identifiant.secret"
     *
     * @param auth l'entête Authorization
     * @return l'identifiant et le secret, ou null si ce n'est pas une clé d'API
     */
    private static String[] lireCle(String auth) {
        if (auth == null) {
            return null;
        }
        String cle;
        char separateur;
        if (auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
            cle = auth.substring(7).trim();
            separateur = '.';
        } else if (auth.regionMatches(true, 0, "Basic ", 0, 6)) {
            try {
                cle = new String(Base64.getDecoder().decode(auth.substring(6).trim()), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ex) {
                return null;
            }
            separateur = ':';
        } else {
            return null;
        }
        int i = cle.indexOf(separateur);
        return i > 0 && cle.startsWith(ApiKeyManager.PREFIXE) ? new String[]{cle.substring(0, i), cle.substring(i + 1)} : null;
    }

    /**
     * donne le nom du service que cette servlet offre à d'autres systèmes, avec
     * une clé d'API. Par défaut, les clés d'API ne sont pas acceptées.
     *
     * @return le nom du service, ou null pour ne pas accepter de clé d'API
     * @see ApiKeyManager
     */
    protected String getServiceApi() {
        return null;
    }

    /**
     * valide l'authentification de l'utilisateur
     *
     * @param user son nom
     * @param pass son mot de passe
     * @return le user si il est valide, null sinon
     */
    public User validLogin(String user, String pass) {
        return com.cachat.prj.echo3.security.SecurityManager.getInstance().validLogin(user, pass);
    }

    /**
     * teste si un mot de passe suffit pour authentifier cet utilisateur sur
     * cette servlet, qui ne peut pas demander de second facteur. Par défaut, le
     * refuse si le MFA est obligatoire ou si l'utilisateur l'a activé. Une
     * servlet qui sert d'API à d'autres systèmes peut redéfinir cette méthode.
     *
     * @param user l'utilisateur, dont le mot de passe est valide
     * @return true si l'accès est autorisé
     */
    protected boolean isMotDePasseSuffisant(User user) {
        return MfaManager.getInstance().isMotDePasseSuffisant(user);
    }

    /**
     * donne le nom par défaut de l'instance de BaseApp en session
     *
     * @return le nom
     */
    public String getAppName() {
        return BaseApp.DEFAULT_INSTANCE_NAME;
    }
}
