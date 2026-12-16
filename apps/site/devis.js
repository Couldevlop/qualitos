/* ==========================================================================
   QualitOS — questionnaire de devis (devis.html)
   Quatre comportements : présélectionner l'offre venue du bouton, montrer
   les questions qui dépendent d'une réponse, vérifier avant l'envoi en
   désignant chaque champ à reprendre, et envoyer en JSON au service.
   Le service refait TOUTES les vérifications : celles-ci n'existent que
   pour épargner un aller-retour au visiteur.
   ========================================================================== */
(function () {
  'use strict';

  var form = document.getElementById('formulaire-devis');
  var retour = document.getElementById('retour-devis');
  var boite = document.getElementById('erreurs-devis');
  if (!form || !retour || !boite) return;

  var ADRESSE = 'contact@qualitos.fr';
  var MULTIPLES = ['certifications', 'visees', 'reprise_types', 'formations'];

  // ---------- l'offre venue du bouton « Demander un devis » ----------
  var offre = new URLSearchParams(window.location.search).get('offre');
  var choixOffre = form.elements.namedItem('offre');
  if (offre && choixOffre && choixOffre.querySelector('option[value="' + offre.replace(/[^a-z]/g, '') + '"]')) {
    choixOffre.value = offre;
  }

  // ---------- les questions conditionnelles ----------
  // Sans script, tout est visible. Avec, un bloc n'apparaît que si la réponse
  // qui l'ouvre est donnée ; masqué, ses champs sont DÉSACTIVÉS, donc ni
  // vérifiés ni envoyés.
  var conditions = Array.prototype.slice.call(form.querySelectorAll('[data-si]'));

  function coche(nom) {
    return Array.prototype.some.call(form.querySelectorAll('input[name="' + nom + '"]'),
      function (c) { return c.checked; });
  }

  function remplie(condition) {
    var morceaux = condition.split('=');
    if (morceaux.length === 2) {
      var choisi = form.querySelector('input[name="' + morceaux[0] + '"]:checked');
      return !!choisi && choisi.value === morceaux[1];
    }
    // « visees » : au moins une case cochée, ou une certification saisie.
    var libre = form.elements.namedItem(condition + '_autre');
    return coche(condition) || !!(libre && libre.value.trim());
  }

  function actualise() {
    conditions.forEach(function (bloc) {
      var visible = remplie(bloc.getAttribute('data-si'));
      bloc.hidden = !visible;
      Array.prototype.forEach.call(bloc.querySelectorAll('input, select, textarea'), function (champ) {
        champ.disabled = !visible;
      });
    });
  }

  form.addEventListener('change', actualise);
  form.addEventListener('input', actualise);
  actualise();

  // ---------- le jeton daté (voir apps/site-contact/app/jeton.py) ----------
  // Demandé à l'affichage, renouvelé toutes les heures : il périme au bout de
  // deux, et un questionnaire long peut rester ouvert le temps d'aller
  // chercher un chiffre.
  var jeton = '';
  function demandeJeton() {
    var adresse = form.getAttribute('data-jeton');
    if (!adresse || !window.fetch) return;
    fetch(adresse, { headers: { Accept: 'application/json' } })
      .then(function (r) { return r.ok ? r.json() : null; })
      .then(function (corps) { if (corps && corps.jeton) jeton = corps.jeton; })
      .catch(function () { /* sans jeton : le service le dira */ });
  }
  demandeJeton();
  window.setInterval(demandeJeton, 60 * 60 * 1000);

  // ---------- lecture et vérification ----------
  function libelle(nom) {
    if (nom === 'consentement') return 'Accord pour être recontacté';
    var champ = form.elements.namedItem(nom);
    var groupe = document.getElementById(nom);
    if (groupe && groupe.tagName === 'FIELDSET') return groupe.querySelector('legend').textContent.trim();
    if (champ && champ.id) {
      var etiquette = form.querySelector('label[for="' + champ.id + '"]');
      if (etiquette) return etiquette.childNodes[0].textContent.trim();
    }
    return nom;
  }

  function valeurs() {
    var sortie = {};
    new FormData(form).forEach(function (v, k) {
      v = String(v).trim();
      if (MULTIPLES.indexOf(k) >= 0) {
        (sortie[k] = sortie[k] || []).push(v);
      } else {
        sortie[k] = v;
      }
    });
    sortie.consentement = !!(form.elements.namedItem('consentement') || {}).checked;
    return sortie;
  }

  function nettoie() {
    Array.prototype.forEach.call(form.querySelectorAll('[aria-invalid]'), function (c) {
      c.removeAttribute('aria-invalid');
    });
    boite.hidden = true;
    boite.textContent = '';
  }

  function cible(nom) {
    var groupe = document.getElementById(nom);
    if (groupe && groupe.tagName === 'FIELDSET') return groupe.querySelector('input') || groupe;
    return form.elements.namedItem(nom);
  }

  function signale(erreurs) {
    var liste = document.createElement('ul');
    erreurs.forEach(function (erreur) {
      var element = cible(erreur.champ);
      var marque = document.getElementById(erreur.champ) || element;
      if (marque && marque.setAttribute) marque.setAttribute('aria-invalid', 'true');
      var lien = document.createElement('a');
      lien.href = '#' + ((element && element.id) || erreur.champ);
      lien.textContent = libelle(erreur.champ) + ' : ' + erreur.message;
      lien.addEventListener('click', function (e) {
        e.preventDefault();
        if (element && element.focus) element.focus();
      });
      var item = document.createElement('li');
      item.appendChild(lien);
      liste.appendChild(item);
    });
    var titre = document.createElement('p');
    titre.textContent = erreurs.length > 1
      ? erreurs.length + ' réponses à reprendre avant l’envoi :'
      : 'Une réponse à reprendre avant l’envoi :';
    boite.appendChild(titre);
    boite.appendChild(liste);
    boite.hidden = false;
    boite.focus();
  }

  function verifie(v) {
    var erreurs = [];
    Array.prototype.forEach.call(form.querySelectorAll('input, select, textarea'), function (champ) {
      if (champ.disabled || champ.type === 'radio' || champ.type === 'checkbox' || champ.name === 'piege') return;
      if (!champ.checkValidity()) {
        var message = champ.validity.valueMissing ? 'obligatoire'
          : champ.validity.typeMismatch ? 'format non reconnu'
          : (champ.validity.rangeUnderflow || champ.validity.rangeOverflow || champ.validity.stepMismatch
              || champ.validity.badInput) ? 'nombre entier entre ' + champ.min + ' et ' + champ.max
          : 'valeur non admise';
        erreurs.push({ champ: champ.name, message: message });
      }
    });
    ['certifie', 'reprise', 'sso'].forEach(function (nom) {
      if (!v[nom]) erreurs.push({ champ: nom, message: 'choisissez une réponse' });
    });
    if (v.certifie === 'oui' && !(v.certifications || []).length && !v.certifications_autre) {
      erreurs.push({ champ: 'certifications', message: 'indiquez au moins une certification' });
    }
    if (v.reprise === 'oui' && !(v.reprise_types || []).length) {
      erreurs.push({ champ: 'reprise_types', message: 'indiquez ce qui est à reprendre' });
    }
    if (!v.consentement) erreurs.push({ champ: 'consentement', message: 'nécessaire pour vous répondre' });
    return erreurs;
  }

  // ---------- envoi ----------
  function dire(texte) {
    retour.textContent = texte;
    retour.hidden = false;
  }

  // Le service est en panne : la messagerie s'ouvre avec l'essentiel, pour
  // que rien de ce qui vient d'être saisi ne soit perdu.
  function parCourriel(v) {
    var lignes = ['nom', 'fonction', 'organisation', 'pays', 'courriel', 'telephone', 'offre',
      'contributeurs', 'commentaire']
      .filter(function (k) { return v[k]; })
      .map(function (k) { return libelle(k) + ' : ' + v[k]; });
    window.location.href = 'mailto:' + ADRESSE
      + '?subject=' + encodeURIComponent('Demande de devis QualitOS' + (v.organisation ? ' — ' + v.organisation : ''))
      + '&body=' + encodeURIComponent(lignes.join('\n'));
    dire('L’envoi n’a pas abouti. Votre messagerie s’ouvre avec l’essentiel de la demande ; '
      + 'vous pouvez aussi écrire à ' + ADRESSE + '. Vos réponses restent dans la page.');
  }

  form.addEventListener('submit', function (e) {
    e.preventDefault();
    nettoie();
    retour.hidden = true;
    var v = valeurs();
    var erreurs = verifie(v);
    if (erreurs.length) {
      signale(erreurs);
      return;
    }

    var bouton = form.querySelector('button[type="submit"]');
    bouton.disabled = true;
    dire('Envoi en cours…');

    fetch(form.getAttribute('data-endpoint'), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(Object.assign({}, v, { jeton: jeton }))
    })
      .then(function (r) {
        return r.json().catch(function () { return {}; })
          .then(function (corps) { return { ok: r.ok, statut: r.status, corps: corps }; });
      })
      .then(function (reponse) {
        if (reponse.ok) {
          form.reset();
          actualise();
          dire('Demande reçue. Nous revenons vers vous avec une proposition, ou avec nos questions, '
            + 'sous un jour ouvré.');
          retour.focus();
          return;
        }
        if (reponse.statut === 422 && reponse.corps.champ) {
          signale([{ champ: reponse.corps.champ, message: reponse.corps.message || 'à reprendre' }]);
          retour.hidden = true;
          return;
        }
        if (reponse.statut === 400) demandeJeton();
        if (reponse.statut >= 400 && reponse.statut < 500) {
          dire(reponse.corps.message || 'La demande n’a pas été acceptée.');
          retour.focus();
          return;
        }
        parCourriel(v);
      })
      .catch(function () { parCourriel(v); })
      .then(function () { bouton.disabled = false; });
  });
})();
