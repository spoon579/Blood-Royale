'use strict';
var qrFor = null, qrSvg = '';
/** Fills every .qr on the page with the address phones should open. */
function drawQr(url) {
  if (qrFor !== url) {
    qrFor = url; qrSvg = '';
    if (url) { var q = qrcode(0, 'M'); q.addData(url); q.make(); qrSvg = q.createSvgTag({ cellSize: 4, margin: 8, scalable: true }); }
  }
  document.querySelectorAll('.qr').forEach(function (el) { if (el.qrFor !== url) { el.innerHTML = qrSvg; el.qrFor = url; } el.hidden = !url; });
  document.querySelectorAll('.url').forEach(function (el) { el.textContent = url || 'Connect this tablet to Wi-Fi to get a code.'; });
}
