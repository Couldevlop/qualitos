/* ==========================================================================
   QualitOS — mesure d'audience (Umami, auto-hébergé, ADR 0163)
   Le script de mesure est servi par NOTRE domaine (/script.js) et envoie à
   NOTRE domaine (/api/send) : la politique de contenu reste « 'self' ».
   Umami ne dépose aucun cookie et ne conserve pas l'adresse IP ; on lui
   demande en plus de respecter « Do Not Track ».

   L'identifiant du site n'existe qu'une fois le site déclaré dans Umami : il
   n'est donc pas écrit ici, mais lu dans /audience/identifiant, que le
   déploiement sert depuis une ConfigMap (cf. infra/k8s/site/site.yaml). Tant
   qu'il manque, rien n'est chargé et rien n'est mesuré.
   ========================================================================== */
(function () {
  'use strict';
  if (!window.fetch) return;
  fetch('/audience/identifiant', { headers: { Accept: 'text/plain' } })
    .then(function (r) { return r.ok ? r.text() : ''; })
    .then(function (texte) {
      var identifiant = (texte || '').trim();
      if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(identifiant)) return;
      var script = document.createElement('script');
      script.defer = true;
      script.src = '/script.js';
      script.setAttribute('data-website-id', identifiant);
      script.setAttribute('data-do-not-track', 'true');
      script.setAttribute('data-domains', 'qualitos.fr');
      document.body.appendChild(script);
    })
    .catch(function () { /* pas de mesure */ });
})();
