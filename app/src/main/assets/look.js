/* What a person sees on this page right now, as a list. Runs only while Veyro is doing something you asked. */
(function () {
  var KEY = Symbol.for('veyro'), S = window[KEY];
  if (!S) {
    S = { els: [], at: Date.now() };
    try { Object.defineProperty(window, KEY, { value: S, enumerable: false }); } catch (e) { window[KEY] = S; }
    try { new MutationObserver(function () { S.at = Date.now(); }).observe(document, { childList: true, subtree: true, characterData: true }); } catch (e) { }
  }
  var vv = window.visualViewport || { offsetLeft: 0, offsetTop: 0, width: innerWidth, height: innerHeight, scale: 1 };
  var W = Math.min(vv.width, innerWidth || vv.width), H = vv.height, ox = vv.offsetLeft, oy = vv.offsetTop, k = vv.scale * (window.devicePixelRatio || 1);
  var out = [], els = [], told = {}, secret = false, looked = 0;
  var SKIP = /^(SCRIPT|STYLE|NOSCRIPT|TEMPLATE|HEAD|META|LINK|OPTION|svg|SVG|path|AUDIO|OBJECT)$/, TYPES = /^(text|search|email|tel|number|url|date|time|month|week|datetime-local|)$/;
  var ROLES = /^(button|link|tab|menuitem|menuitemradio|menuitemcheckbox|option|checkbox|radio|switch|combobox)$/;
  function clean(s) { return (s || '').replace(/[\u200b-\u200f\u2060\ufeff]/g, '').replace(/\s+/g, ' ').trim(); }
  function css(e) { return getComputedStyle(e); }
  function role(e) { return (e.getAttribute('role') || '').toLowerCase(); }
  function field(e) { return e.tagName === 'TEXTAREA' || (e.tagName === 'INPUT' && TYPES.test((e.getAttribute('type') || '').toLowerCase())) || (e.isContentEditable && !(e.parentElement && e.parentElement.isContentEditable)); }
  function tapable(e, s) {
    var t = e.tagName, r = role(e);
    if ((t === 'A' && e.hasAttribute('href')) || t === 'BUTTON' || t === 'SUMMARY' || t === 'SELECT' || ROLES.test(r) || e.hasAttribute('onclick')) return true;
    if (t === 'INPUT') return !field(e) && e.type !== 'hidden' && e.type !== 'password';
    if (t === 'LABEL' && e.control && /^(checkbox|radio)$/.test(e.control.type)) { var c = e.control.getBoundingClientRect(); return c.width < 4 || +css(e.control).opacity === 0 || css(e.control).display === 'none' || css(e.control).visibility === 'hidden'; }
    return s.cursor === 'pointer' && e.parentElement && css(e.parentElement).cursor !== 'pointer' && t !== 'BODY' && t !== 'HTML' && t !== 'LABEL';
  }
  function block(n) { for (var e = n.parentElement; e && /^inline$|^contents$/.test(css(e).display); e = e.parentElement); return e; }
  /* The words inside, with a gap where the eye sees one. */
  function words(e, most) {
    var w = document.createTreeWalker(e, NodeFilter.SHOW_TEXT), n, last = null, s = '', glued = false;
    while ((n = w.nextNode()) && s.length < most) {
      var t = clean(n.nodeValue), p = n.parentElement;
      if (!t || !p || SKIP.test(p.tagName)) continue;
      var r = p.getBoundingClientRect(), c = css(p);
      if ((r.width < 2 && r.height < 2 && c.display !== 'contents') || c.visibility === 'hidden' || c.display === 'none') continue;
      if (p.closest && p.closest('s,del,strike') || /line-through/.test(c.textDecorationLine || '')) t = 'was ' + t;
      var b = block(n);
      s += (!s ? '' : b !== last ? ' \u00b7 ' : glued && /[A-Za-z\u0900-\u097f]$/.test(s) && /^[A-Za-z\u0900-\u097f]/.test(n.nodeValue) ? '' : ' ') + t;
      last = b; glued = !/\s$/.test(n.nodeValue);
    }
    return s;
  }
  function label(e) {
    var a = clean(e.getAttribute('aria-label')), by = e.getAttribute('aria-labelledby'), t = '';
    if (a) return a;
    if (by) by.split(/\s+/).forEach(function (i) { var x = document.getElementById(i); if (x) t += ' ' + words(x, 120); });
    if (clean(t)) return clean(t);
    if (e.labels && e.labels.length) t = words(e.labels[0], 120);
    if (clean(t)) return clean(t);
    var i = e.querySelector && e.querySelector('img[alt]:not([alt=""]),[aria-label],svg title');
    return clean(e.placeholder || e.getAttribute('title') || e.getAttribute('alt') || (i ? i.getAttribute('alt') || i.getAttribute('aria-label') || i.textContent : '') || '');
  }
  /* Is it really on top there, or is something in front of it? */
  function front(e, l, t, r, b) {
    var root = e.getRootNode(), pts = [[(l + r) / 2, (t + b) / 2], [l + Math.min(12, (r - l) / 3), t + Math.min(9, (b - t) / 3)], [r - Math.min(12, (r - l) / 3), b - Math.min(9, (b - t) / 3)]];
    for (var i = 0; i < 3; i++) {
      var x = (root.elementFromPoint ? root : document).elementFromPoint(pts[i][0], pts[i][1]);
      for (var y = x; y; y = y.parentElement) if (y === e) return pts[i];
      if (x && x.contains && x.contains(e) && !(x.shadowRoot)) return pts[i];
    }
    return null;
  }
  function add(e, kind, text, rect, flags) {
    var l = Math.max(rect.left, ox), t = Math.max(rect.top, oy), r = Math.min(rect.right, ox + W), b = Math.min(rect.bottom, oy + H);
    if (r - l < 3 || b - t < 3 || out.length > 230) return false;
    var p = front(e, l, t, r, b);
    if (!p) return false;
    var mark = kind + text + Math.round(l / 6) + ':' + Math.round(t / 6);
    if (told[mark]) return true;
    told[mark] = 1;
    els.push(e);
    out.push([kind, text.slice(0, 260), Math.round((l - ox) * k), Math.round((t - oy) * k), Math.round((r - ox) * k), Math.round((b - oy) * k), Math.round((p[0] - ox) * k), Math.round((p[1] - oy) * k), flags || 0]);
    return true;
  }
  function choice(e) { var o = [], i; for (i = 0; i < e.options.length && i < 14; i++) o.push(clean(e.options[i].text)); return (label(e) ? label(e) + ': ' : '') + clean((e.options[e.selectedIndex] || {}).text) + ' (choices: ' + o.join(', ') + ')'; }
  function walk(e, inside) {      /* inside: these words were already told, only look for things to tap */
    if (!e || e.nodeType !== 1 || SKIP.test(e.tagName) || ++looked > 9000 || e.getAttribute('aria-hidden') === 'true' && !e.querySelector('input,a,button')) return;
    var s = css(e);
    if (s.display === 'none' || +s.opacity === 0) return;
    var r = e.getBoundingClientRect(), hidden = s.visibility === 'hidden', off = r.bottom < oy - 4 || r.top > oy + H + 4 || r.right < ox - 4 || r.left > ox + W + 4;
    if (off && r.height > 0 && r.width > 0 && s.display !== 'contents' && e.tagName !== 'BODY' && s.position !== 'static') return;
    if (off && r.height > H && e.tagName !== 'BODY' && e.tagName !== 'HTML' && !e.children.length) return;
    if (!hidden && !off) {
      if (e.tagName === 'INPUT' && e.type === 'password') { if (r.width > 8 && r.height > 8) secret = true; return; }
      if (e.tagName === 'IFRAME') { if (r.width * r.height > W * H * .12) add(e, 'embedded box', clean(e.title || ''), r); return; }
      if (e.tagName === 'VIDEO') { add(e, 'video', e.paused ? 'not playing' : 'playing', r); return; }
      if (field(e)) {
        var a = (e.getAttribute('autocomplete') || '') + ' ' + (e.name || '') + ' ' + (e.id || ''), no = /\bcc-|cardnumber|card-number|\bcvv|\bcvc|one-time-code|\botp\b/i.test(a), v = no ? '' : clean(e.value !== undefined ? e.value : e.innerText);
        add(e, no ? 'private box, only for the user' : 'field', (label(e) || clean(e.name)) + (v ? ' = ' + v : ''), r, no ? 0 : 2);
        return;
      }
      if (tapable(e, s)) {
        if (e.tagName === 'SELECT') { add(e, 'choice', choice(e), r, 4); return; }
        var box = e.tagName === 'INPUT' && /^(checkbox|radio)$/.test(e.type) || /checkbox|radio|switch/.test(role(e)) || e.tagName === 'LABEL', own_ = e.tagName === 'LABEL' && e.control, on = e.checked || own_ && e.control.checked || e.getAttribute('aria-checked') === 'true' || e.getAttribute('aria-selected') === 'true' || e.getAttribute('aria-pressed') === 'true';
        var t = e.tagName === 'INPUT' ? clean(e.value) && !box ? clean(e.value) : label(e) : words(e, 260) || label(e);
        var parts = e.tagName !== 'INPUT' ? e.querySelectorAll('a[href],button,input,select,textarea') : [], big = r.height > H * .7;
        if (!(big && !t) && !(parts.length > 1 && t.length > 120)) {
          add(e, box ? 'switch' : e.tagName === 'A' ? 'link' : 'button', t, r, 1 | (on ? 8 : 0));
          for (var j = 0; j < parts.length; j++) walk(parts[j], false);
          return;
        }
      }
      var own = false, c;
      for (c = e.firstChild; c; c = c.nextSibling) if (c.nodeType === 3 && clean(c.nodeValue)) { own = true; break; }
      if (own && !inside) {
        var links = e.querySelector('a[href],button,input,select,textarea,[role=button]');
        var text = words(e, 700);
        if (links && (r.height > H * .8 || text.length > 320)) {                          /* a whole section with some loose words: tell those, then look inside */
          for (text = '', c = e.firstChild; c; c = c.nextSibling) if (c.nodeType === 3) text += ' ' + clean(c.nodeValue);
          text = clean(text); inside = 'loose';
        }
        if (e.tagName === 'LABEL' && e.control && !e.contains(e.control)) text = '';        /* the box itself says its name */
        if (text.length > 1 || /\d/.test(text)) add(e, /^H[1-6]$/.test(e.tagName) ? 'heading' : 'text', text, r);
        if (!links && text.length < 700) return;
        for (c = e.firstElementChild; c; c = c.nextElementSibling) walk(c, inside !== 'loose');
        return;
      }
      if (!inside && e.tagName === 'IMG' && clean(e.alt) && r.width > 40 && r.height > 24) { add(e, 'picture', clean(e.alt), r); return; }
    }
    if (e.shadowRoot) for (var h = e.shadowRoot.firstElementChild; h; h = h.nextElementSibling) walk(h, inside);
    for (var d = e.firstElementChild; d; d = d.nextElementSibling) walk(d, inside);
  }
  walk(document.body, false);
  S.els = els;
  var tall = Math.max(document.documentElement.scrollHeight, document.body ? document.body.scrollHeight : 0) - innerHeight;
  return { items: out, secret: secret, title: clean(document.title), url: location.href, down: tall > 40 ? Math.min(100, Math.round(100 * (window.scrollY || 0) / tall)) : -1 };
})()
