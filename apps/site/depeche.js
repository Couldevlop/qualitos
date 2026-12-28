/* ==========================================================================
   QualitOS — la ligne « Flash info » de l'accueil (ADR 0180)
   Elle annonce le dernier article publié. Aucun article, service en panne ou
   script bloqué : la ligne reste cachée, et la page est la même.
   Fermée, elle le reste pour cet article ; le suivant reparaît.
   ========================================================================== */
(function () {
  'use strict';
  var CLE = 'qualitos.depeche.fermee';
  var ligne = document.getElementById('depeche');
  if (!ligne || !window.fetch) return;

  function fermee() {
    try { return localStorage.getItem(CLE); } catch (e) { return null; }
  }
  function retiens(adresse) {
    try { localStorage.setItem(CLE, adresse); } catch (e) { /* stockage refusé : elle reviendra */ }
  }

  fetch('/articles/dernier.json', { headers: { Accept: 'application/json' } })
    .then(function (r) { return r.ok ? r.json() : null; })
    .then(function (corps) {
      var article = corps && corps.article;
      if (!article || !/^\/articles\/[a-z0-9-]+$/.test(article.adresse) || article.adresse === fermee()) return;
      // Le titre est du texte, jamais du HTML.
      ligne.querySelector('.depeche__titre').textContent = article.titre;
      ligne.querySelector('.depeche__lien').setAttribute('href', article.adresse);
      ligne.querySelector('.depeche__fermer').addEventListener('click', function () {
        retiens(article.adresse);
        ligne.hidden = true;
        // Le bouton disparaît : le clavier repart du début de la page.
        document.querySelector('.marque').focus();
      });
      ligne.hidden = false;
    })
    .catch(function () { /* rien à annoncer */ });
})();
