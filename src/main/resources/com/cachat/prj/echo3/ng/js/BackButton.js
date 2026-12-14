BackButton = {};

BackButton.Sync = Core.extend(Echo.Sync.Button, {
    $load: function () {
        console.log("BackButton load");
        Echo.ComponentFactory.registerType("BackButton", this);
        componentType : "BackButton";
        if (window.history && history.pushState) {
            let sasInitialise = false;

            function initialiserSasHistorique() {
                if (sasInitialise)
                    return;
                sasInitialise = true;

                console.log('BackButton : add event manager');
                history.pushState(-1, '');
                history.pushState(0, '');
                history.pushState(1, '');
                history.go(-1); // Place le curseur sur l'état 0
            }

            window.addEventListener('load', function () {
                initialiserSasHistorique();

                // Ré-arme au premier clic pour contourner la sécurité anti-spam de Chrome/Mobile
                document.addEventListener('click', function () {
                    if (history.state === null) {
                        sasInitialise = false;
                        initialiserSasHistorique();
                    }
                }, {once: true});

                window.addEventListener('popstate', function (event) {
                    const state = event.state;

                    // On ignore l'état 0 (qui correspond au recentrage de history.go) et les états vides
                    if (state === -1 || state === 1) {
                        const direction = state > 0 ? 'next' : 'previous';
                        console.log('BackButton : event', direction);

                        // Recentre immédiatement l'historique sur 0
                        history.go(-state);

                        // Si l'utilisateur a fait "Précédent" (-1), on clique sur la flèche à droite
                        if (state < 0) {
                            console.log("BACK BUTTON !");
                            this.fireEvent({type: "action", source: this, actionCommand: this.get("actionCommand")});
                        }
                    }
                }, false);
            }, false);
        }
    },
    renderAdd: function (update, parentElement) {
        console.log("BackButton renderAdd");

    },

    renderDispose: function (update) {
        console.log("BackButton renderDispose");
    },

    renderUpdate: function (update) {
        console.log("BackButton renderUpdate");
    }
});
