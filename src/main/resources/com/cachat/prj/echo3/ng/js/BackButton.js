BackButton = {};
BackButton = Core.extend(Echo.Component, {
    $load: function () {
        Echo.ComponentFactory.registerType("BackButton", this);
    },
    componentType: "BackButton"
});
BackButton.Sync = Core.extend(Echo.Render.ComponentSync, {
    $load: function () {
        Echo.Render.registerPeer("BackButton", this);
        componentType : "BackButton";
    },
    renderDisplay: function (update, parentElement) {
    },
    sasInitialise: false,
    renderAdd: function (update, parentElement) {
        if (this) {
            if (this.component){
                            }else{
                return;
            }
        }
        const _this = this;


        if (window.history && history.pushState ) {
            _this.initialiserSasHistorique();

            // Ré-arme au premier clic pour contourner la sécurité anti-spam de Chrome/Mobile
            document.addEventListener('click', function () {
                if (history.state === null) {
                    _this.sasInitialise = false;
                    _this.initialiserSasHistorique();
                }
            }, {once: true});
            if (window._echo3PopState) {
                //console.log("BackButton event handler already there");
            } else {
                //console.log("BackButton event handler adding");
                window._echo3PopState = function (event) {
                    const state = event.state;
                     console.log('BackButton : event state', state);
                    if (state === -1 || state === 1) {
                        const direction = state > 0 ? 'forward' : 'back';
                        console.log('BackButton : event', direction);
                        history.go(-state);
                        if (state !== 0) {
                            if (_this) {
                                if (_this.component) {
                                    _this.component.fireEvent({type: "action", source: _this.component, actionCommand: direction});
                                }
                            }
                        }
                    }
                };
                window.addEventListener('popstate', window._echo3PopState, false);
            }
        }
    },

    renderDispose: function (update) {
        console.log("BackButton renderDispose");
        if (window._echo3PopState) {
            window.removeEventListener('popstate', window._echo3PopState);
        }
        window._echo3PopState=null;
    },

    renderUpdate: function (update) {
    },

    initialiserSasHistorique: function () {
        if (this.sasInitialise) {
            console.log("BackButton : already init");
            return;
        } else {
            console.log("BackButton : init");
        }
        this.sasInitialise = true;

        console.log('BackButton : add event manager');
        history.pushState(-1, '');
        history.pushState(0, '');
        history.pushState(1, '');
        history.go(-1); // Place le curseur sur l'état 0
    }

});
