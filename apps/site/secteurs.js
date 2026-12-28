/* ==========================================================================
   QualitOS — page « Secteurs »
   Le contenu est dans la page. Ce script affiche la vue que l'ancre désigne
   (#aero, #auto, #sante, #agro, #indus, #serv, ou l'accueil des secteurs) et
   range les cinq rubriques d'une fiche en onglets. Sans lui, tout se suit.
   ========================================================================== */
(function () {
  'use strict';

  // Posé avant le premier affichage : sans cela, l'accueil et les six fiches
  // apparaîtraient à la suite, puis disparaîtraient.
  document.documentElement.classList.add('secteurs-js');

  function preparer() {
    var vues = Array.prototype.slice.call(document.querySelectorAll('.secteurs__vue'));
    var accueil = document.getElementById('secteurs');

    // ---------- les onglets d'une fiche ----------
    // Même motif ARIA que les offres de l'accueil : flèches gauche/droite,
    // Début, Fin.
    var ouvrirPremier = {};

    vues.forEach(function (vue) {
      var liste = vue.querySelector('[role="tablist"]');
      if (!liste) return;
      var onglets = Array.prototype.slice.call(liste.querySelectorAll('[role="tab"]'));
      var panneaux = onglets.map(function (o) { return document.getElementById(o.getAttribute('aria-controls')); });

      function choisir(i, focus) {
        onglets.forEach(function (o, j) {
          var actif = j === i;
          o.setAttribute('aria-selected', actif ? 'true' : 'false');
          o.tabIndex = actif ? 0 : -1;
          panneaux[j].hidden = !actif;
        });
        if (focus) onglets[i].focus();
      }

      onglets.forEach(function (o, i) {
        // Un panneau sans lien n'est atteint au clavier que s'il prend le focus.
        if (!panneaux[i].querySelector('a')) panneaux[i].tabIndex = 0;
        o.addEventListener('click', function () { choisir(i, false); });
        o.addEventListener('keydown', function (e) {
          var n = onglets.length, cible = null;
          if (e.key === 'ArrowRight') cible = (i + 1) % n;
          else if (e.key === 'ArrowLeft') cible = (i - 1 + n) % n;
          else if (e.key === 'Home') cible = 0;
          else if (e.key === 'End') cible = n - 1;
          if (cible !== null) { e.preventDefault(); choisir(cible, true); }
        });
      });

      liste.hidden = false;
      choisir(0, false);
      ouvrirPremier[vue.id] = function () { choisir(0, false); };
    });

    // ---------- la vue suit l'ancre ----------
    function vueDemandee() {
      var cle = location.hash.slice(1);
      if (!cle) return accueil;
      return vues.filter(function (v) { return v.id === cle; })[0];
    }

    function montrer(vue) {
      vues.forEach(function (v) { v.classList.toggle('secteurs__vue--active', v === vue); });
      if (ouvrirPremier[vue.id]) ouvrirPremier[vue.id]();
      window.scrollTo({ top: 0, behavior: 'instant' });
    }

    montrer(vueDemandee() || accueil);

    window.addEventListener('hashchange', function () {
      var vue = vueDemandee();
      // « Aller au contenu » change aussi l'ancre : la fiche lue reste en place.
      if (!vue) return;
      montrer(vue);
      // Le lien suivi vient de disparaître avec sa vue : le focus repart du
      // titre de la nouvelle, que le lecteur d'écran annonce.
      vue.querySelector('h1').focus({ preventScroll: true });
    });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', preparer);
  else preparer();
})();
