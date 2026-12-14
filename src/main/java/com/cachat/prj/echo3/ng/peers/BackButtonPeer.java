package com.cachat.prj.echo3.ng.peers;

import com.cachat.prj.echo3.ng.BackButton;
import nextapp.echo.app.Component;
import nextapp.echo.app.util.Context;
import nextapp.echo.webcontainer.AbstractComponentSynchronizePeer;
import nextapp.echo.webcontainer.ServerMessage;
import nextapp.echo.webcontainer.Service;
import nextapp.echo.webcontainer.WebContainerServlet;
import nextapp.echo.webcontainer.service.JavaScriptService;

/**
 *
 * @author scachat
 */
public class BackButtonPeer extends AbstractComponentSynchronizePeer {

    private static final Service JS_SERVICE = JavaScriptService.forResource("com.cachat.prj.echo3.ng.js.BackButton", "com/cachat/prj/echo3/ng/js/BackButton.js");

    static {
        WebContainerServlet.getServiceRegistry().add(JS_SERVICE);
    }

    public BackButtonPeer() {
        addEvent(new AbstractComponentSynchronizePeer.EventPeer("action", BackButton.ACTION_EVENT) {
            @Override
            public boolean hasListeners(Context context, Component component) {
                return true;
            }
        });
    }

    /**
     * @see
     * nextapp.echo.webcontainer.ComponentSynchronizePeer#getComponentClass()
     */
    @Override
    public Class getComponentClass() {
        return BackButton.class;
    }

    @Override
    public String getClientComponentType(boolean shortType) {
        return "BackButton";
    }


    @Override
    public void init(Context context, Component component) {
        super.init(context, component);
        ServerMessage serverMessage = (ServerMessage) context
                .get(ServerMessage.class);
        serverMessage.addLibrary(JS_SERVICE.getId());
    }
}
