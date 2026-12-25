// The phone opens the app for this address by itself, and this page is only seen when it does not. The answer from
// Cellarion is in the address: it goes into the button, and out of the address and the history of the browser.
(function () {
  var answer = new URLSearchParams(location.search);
  if (!answer.has('code') && !answer.has('error')) return;
  // Only what Cellarion answers with, so that nobody can write anything else into the button.
  var kept = new URLSearchParams();
  ['code', 'state', 'iss', 'error', 'error_description'].forEach(function (name) {
    if (answer.has(name)) kept.set(name, answer.get(name));
  });
  // An ordinary link to this same host would stay in the browser. This one names the app.
  var button = document.getElementById('back');
  button.href = 'intent://' + location.host + location.pathname + '?' + kept + '#Intent;scheme=https;package=app.cellarion.scan;end';
  button.hidden = false;
  document.getElementById('how').hidden = false;
  document.getElementById('nothing').hidden = true;
  history.replaceState(null, '', location.pathname);
}());
