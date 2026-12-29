'use strict';
/* Shared by the phone and table pages: the question box and short messages. */
var dlg = document.getElementById('dlg'), shownAsk = null, shownToast = null, toastTimer;

function showAsk(ask, answer) {
  if (!ask) { shownAsk = null; if (dlg.open) dlg.close(); return; }
  if (shownAsk === ask.id) return;
  shownAsk = ask.id;
  dlg.innerHTML = '<form method="dialog"><h3>' + ask.t + '</h3>' + ask.b + '<div class="row" style="margin-top:14px">' +
    ask.btn.map(function (b) { return '<button value="' + b[0] + '" class="' + (b[2] ? 'go' : '') + '">' + b[1] + '</button>'; }).join('') +
    (ask.solid ? '' : '<button value="" formnovalidate>Cancel</button>') + '</div></form>';
  var form = dlg.querySelector('form');
  form.onsubmit = function (e) {
    e.preventDefault();
    var f = {};
    new FormData(form).forEach(function (v, k) { f[k] = v; });
    form.querySelectorAll('button').forEach(function (b) { b.disabled = true; });
    var id = ask.id;
    answer({ a: 'answer', id: id, v: e.submitter ? e.submitter.value : '', f: f }, function () {
      // It didn't get through, so let them try again.
      if (shownAsk === id) form.querySelectorAll('button').forEach(function (b) { b.disabled = false; });
    });
  };
  dlg.oncancel = function (e) { e.preventDefault(); if (!ask.solid) answer({ a: 'answer', id: ask.id, v: '' }, function () {}); };
  if (!dlg.open) dlg.showModal();
}

function showToast(t) {
  if (!t || t.id === shownToast) return;
  var first = shownToast === null && t.old;
  shownToast = t.id;
  if (first) return;
  var el = document.getElementById('toast');
  el.textContent = t.x;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(function () { el.textContent = ''; }, 5500);
}

/** Swaps in new HTML without folding away whatever the player had opened. */
function draw(el, html) {
  if (el.shown === html) return;
  var open = {};
  el.querySelectorAll('details').forEach(function (d) { open[d.querySelector('summary').textContent.split(':')[0]] = d.open; });
  var tabs = el.querySelector('.tabs'), x = tabs ? tabs.scrollLeft : 0;
  el.innerHTML = html;
  el.shown = html;
  el.querySelectorAll('details').forEach(function (d) { if (open[d.querySelector('summary').textContent.split(':')[0]]) d.open = true; });
  tabs = el.querySelector('.tabs');
  if (tabs) tabs.scrollLeft = x;
}

/** Taps, ticks and choices on anything marked data-a become messages to the game. */
function listen(send) {
  document.addEventListener('click', function (e) {
    var b = e.target.closest('button[data-a]');
    if (b && !b.disabled && !dlg.contains(b)) send({ a: b.dataset.a, d: Object.assign({}, b.dataset) });
  });
  document.addEventListener('change', function (e) {
    var b = e.target;
    if (!b.dataset.a || dlg.contains(b)) return;
    send({ a: b.dataset.a, d: Object.assign({}, b.dataset), v: b.type === 'checkbox' ? b.checked : b.value });
  });
}
