/*!
 * MONOLITH Cloth Flag Engine
 * Rebuild of the original MONOLITH flag motion using vector-preserving cloth deformation.
 * Local-only: consumes FlagMeister's inline SVG data; never fetches flag assets.
 */
(function (global) {
  "use strict";

  if (global.MonolithClothFlagEngine) return;

  var SVG_NS = "http://www.w3.org/2000/svg";
  var CYCLE_MS = 2600;
  var GRID_X = 18;
  var GRID_Y = 10;
  var active = new WeakMap();
  var styleId = "monolith-cloth-flag-engine-style";

  function addStyles() {
    if (document.getElementById(styleId)) return;
    var style = document.createElement("style");
    style.id = styleId;
    style.textContent =
      ".mcfe-flag{position:relative;display:inline-block;vertical-align:middle;overflow:hidden;line-height:0;isolation:isolate}" +
      ".mcfe-flag canvas,.mcfe-flag svg{display:block;width:100%;height:100%}" +
      ".mcfe-flag canvas{position:absolute;inset:0}" +
      ".mcfe-flag__source{position:absolute;width:1px;height:1px;opacity:0;pointer-events:none}";
    (document.head || document.documentElement).appendChild(style);
  }

  function originalMoroccoSVG() {
    return '<svg xmlns="' + SVG_NS + '" viewBox="0 0 38 24" preserveAspectRatio="none">' +
      '<defs>' +
      '<linearGradient id="moroccoRed" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#e32636"/><stop offset=".5" stop-color="#c1272d"/><stop offset="1" stop-color="#a91f26"/></linearGradient>' +
      '<linearGradient id="poleGold" x1="0" y1="0" x2="1" y2="0"><stop stop-color="#8b641e"/><stop offset=".45" stop-color="#fff0a6"/><stop offset="1" stop-color="#a87924"/></linearGradient>' +
      '<radialGradient id="poleBall" cx=".3" cy=".25"><stop stop-color="#fff6c8"/><stop offset=".45" stop-color="#d9ad4b"/><stop offset="1" stop-color="#76501b"/></radialGradient>' +
      '</defs>' +
      '<rect x="33.2" y="2.5" width="1.6" height="19.5" rx=".8" fill="url(#poleGold)"/>' +
      '<circle cx="34" cy="2.2" r="1.7" fill="url(#poleBall)"/>' +
      '<circle cx="33.5" cy="1.75" r=".55" fill="#fff" opacity=".7"/>' +
      '<rect x="33.5" y="4.5" width=".55" height="9" rx=".28" fill="#fff" opacity=".5"><animate attributeName="opacity" dur="2.8s" begin="-1.4s" repeatCount="indefinite" values=".30;.85;.30" calcMode="spline" keyTimes="0;.5;1" keySplines=".4 0 .6 1;.4 0 .6 1"/></rect>' +
      '<path fill="url(#moroccoRed)"><animate attributeName="d" dur="2.6s" begin="-1.4s" repeatCount="indefinite" calcMode="spline" keyTimes="0;.25;.5;.75;1" keySplines=".4 0 .6 1;.4 0 .6 1;.4 0 .6 1;.4 0 .6 1" values="' +
      'M8 2.4 Q11 2.83 14 3.54 Q17 4.20 20 4.56 Q23 4.64 26 4.42 Q30 4.08 33.2 4 L33.2 20 Q30 20.08 26 20.42 Q23 20.64 20 20.56 Q17 20.20 14 19.54 Q11 18.83 8 18.4 Z;' +
      'M8 4 Q11 3.21 14 2.88 Q17 3.00 20 3.42 Q23 3.88 26 4.17 Q30 4.19 33.2 4 L33.2 20 Q30 20.19 26 20.17 Q23 19.88 20 19.42 Q17 19.00 14 18.88 Q11 19.21 8 20 Z;' +
      'M8 5.6 Q11 5.17 14 4.46 Q17 3.80 20 3.41 Q23 3.36 26 3.58 Q30 3.92 33.2 4 L33.2 20 Q30 19.92 26 19.58 Q23 19.36 20 19.41 Q17 19.80 14 20.46 Q11 21.17 8 21.6 Z;' +
      'M8 4 Q11 4.79 14 5.12 Q17 5.00 20 4.58 Q23 4.12 26 3.83 Q30 3.81 33.2 4 L33.2 20 Q30 19.81 26 19.83 Q23 20.12 20 20.58 Q17 21.00 14 21.12 Q11 20.79 8 20 Z;' +
      'M8 2.4 Q11 2.83 14 3.54 Q17 4.20 20 4.56 Q23 4.64 26 4.42 Q30 4.08 33.2 4 L33.2 20 Q30 20.08 26 20.42 Q23 20.64 20 20.56 Q17 20.20 14 19.54 Q11 18.83 8 18.4 Z"/></path>' +
      '<g><animateTransform attributeName="transform" type="translate" dur="2.6s" begin="-1.4s" repeatCount="indefinite" calcMode="spline" keyTimes="0;.25;.5;.75;1" keySplines=".4 0 .6 1;.4 0 .6 1;.4 0 .6 1;.4 0 .6 1" values="0 .58;0 -.49;0 -.60;0 .49;0 .58"/>' +
      '<path d="M20.6 8.2 L23.07 15.8 L16.61 11.1 L24.59 11.1 L18.13 15.8 Z" fill="none" stroke="#006233" stroke-width="1.2" stroke-linejoin="round" stroke-linecap="round"/></g>' +
      '<path d="M8 2.4 Q11 2.83 14 3.54 Q17 4.20 20 4.56 Q23 4.64 26 4.42 Q30 4.08 33.2 4" fill="none" stroke="#fff" stroke-width=".45" opacity=".30"><animate attributeName="d" dur="2.6s" begin="-1.4s" repeatCount="indefinite" calcMode="spline" keyTimes="0;.25;.5;.75;1" keySplines=".4 0 .6 1;.4 0 .6 1;.4 0 .6 1;.4 0 .6 1" values="' +
      'M8 2.4 Q11 2.83 14 3.54 Q17 4.20 20 4.56 Q23 4.64 26 4.42 Q30 4.08 33.2 4;' +
      'M8 4 Q11 3.21 14 2.88 Q17 3.00 20 3.42 Q23 3.88 26 4.17 Q30 4.19 33.2 4;' +
      'M8 5.6 Q11 5.17 14 4.46 Q17 3.80 20 3.41 Q23 3.36 26 3.58 Q30 3.92 33.2 4;' +
      'M8 4 Q11 4.79 14 5.12 Q17 5.00 20 4.58 Q23 4.12 26 3.83 Q30 3.81 33.2 4;' +
      'M8 2.4 Q11 2.83 14 3.54 Q17 4.20 20 4.56 Q23 4.64 26 4.42 Q30 4.08 33.2 4"/></path>' +
      '</svg>';
  }

  function makeSourceSvg(code) {
    var tag = "flag-" + code;
    if (!global.customElements || !global.customElements.get(tag)) {
      throw new Error("MCFE: missing local FlagMeister element " + tag);
    }
    var element = document.createElement(tag);
    element.setAttribute("detail", "9999");
    var markup = element.svg();
    if (typeof markup !== "string" || markup.indexOf("<svg") < 0) {
      throw new Error("MCFE: FlagMeister did not return inline SVG for " + code);
    }
    return markup;
  }

  function imageFromSvg(markup) {
    return new Promise(function (resolve, reject) {
      var blob = new Blob([markup], { type: "image/svg+xml;charset=utf-8" });
      var url = URL.createObjectURL(blob);
      var image = new Image();
      image.onload = function () { URL.revokeObjectURL(url); resolve(image); };
      image.onerror = function () { URL.revokeObjectURL(url); reject(new Error("MCFE: SVG rasterization failed")); };
      image.src = url;
    });
  }

  function point(x, y, phase, width, height) {
    var nx = x / width;
    var ny = y / height;
    var envelope = Math.sin(Math.PI * nx);
    var waveA = Math.sin((nx * 1.25 + phase) * Math.PI * 2);
    var waveB = Math.sin((nx * 2.1 - phase * .72) * Math.PI * 2);
    var displacement = envelope * (height * (.105 * waveA + .028 * waveB));
    var depth = envelope * (width * (.018 * Math.cos((nx * 1.25 + phase) * Math.PI * 2)));
    return { x: x + depth, y: y + displacement * (0.28 + .72 * ny) };
  }

  function triangle(ctx, image, s0, s1, s2, d0, d1, d2) {
    var denom = s0.x * (s1.y - s2.y) + s1.x * (s2.y - s0.y) + s2.x * (s0.y - s1.y);
    if (Math.abs(denom) < 1e-7) return;
    var a = (d0.x * (s1.y - s2.y) + d1.x * (s2.y - s0.y) + d2.x * (s0.y - s1.y)) / denom;
    var c = (d0.x * (s2.x - s1.x) + d1.x * (s0.x - s2.x) + d2.x * (s1.x - s0.x)) / denom;
    var e = (d0.x * (s1.x * s2.y - s2.x * s1.y) + d1.x * (s2.x * s0.y - s0.x * s2.y) + d2.x * (s0.x * s1.y - s1.x * s0.y)) / denom;
    var b = (d0.y * (s1.y - s2.y) + d1.y * (s2.y - s0.y) + d2.y * (s0.y - s1.y)) / denom;
    var d = (d0.y * (s2.x - s1.x) + d1.y * (s0.x - s2.x) + d2.y * (s1.x - s0.x)) / denom;
    var f = (d0.y * (s1.x * s2.y - s2.x * s1.y) + d1.y * (s2.x * s0.y - s0.x * s2.y) + d2.y * (s0.x * s1.y - s1.x * s0.y)) / denom;
    ctx.save();
    ctx.beginPath();
    ctx.moveTo(d0.x, d0.y); ctx.lineTo(d1.x, d1.y); ctx.lineTo(d2.x, d2.y); ctx.closePath();
    ctx.clip();
    ctx.transform(a, b, c, d, e, f);
    ctx.drawImage(image, 0, 0);
    ctx.restore();
  }

  function paint(state, timestamp) {
    if (!state.running) return;
    var canvas = state.canvas, ctx = state.ctx, image = state.image;
    var w = canvas.width, h = canvas.height;
    var phase = ((timestamp - state.startedAt) % CYCLE_MS) / CYCLE_MS;
    ctx.clearRect(0, 0, w, h);
    var rows = GRID_Y, cols = GRID_X;
    var nodes = [];
    for (var y = 0; y <= rows; y++) {
      nodes[y] = [];
      for (var x = 0; x <= cols; x++) {
        var sx = image.width * x / cols;
        var sy = image.height * y / rows;
        var dx = w * x / cols;
        var dy = h * y / rows;
        nodes[y][x] = { source: { x: sx, y: sy }, dest: point(dx, dy, phase, w, h) };
      }
    }
    for (var gy = 0; gy < rows; gy++) {
      for (var gx = 0; gx < cols; gx++) {
        var p00 = nodes[gy][gx], p10 = nodes[gy][gx + 1];
        var p01 = nodes[gy + 1][gx], p11 = nodes[gy + 1][gx + 1];
        triangle(ctx, image, p00.source, p10.source, p11.source, p00.dest, p10.dest, p11.dest);
        triangle(ctx, image, p00.source, p11.source, p01.source, p00.dest, p11.dest, p01.dest);
      }
    }
    var grad = ctx.createLinearGradient(0, 0, w, 0);
    var lightX = ((phase * 1.25) % 1) * w;
    grad.addColorStop(0, "rgba(0,0,0,.13)");
    grad.addColorStop(Math.max(0, lightX / w - .18), "rgba(0,0,0,.08)");
    grad.addColorStop(Math.min(1, lightX / w), "rgba(255,255,255,.23)");
    grad.addColorStop(Math.min(1, lightX / w + .16), "rgba(255,255,255,.025)");
    grad.addColorStop(1, "rgba(0,0,0,.12)");
    ctx.globalCompositeOperation = "source-atop";
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);
    ctx.globalCompositeOperation = "source-over";
    ctx.strokeStyle = "rgba(255,255,255,.26)";
    ctx.lineWidth = Math.max(1, h * .018);
    ctx.beginPath();
    for (var lx = 0; lx <= cols; lx++) {
      var top = nodes[0][lx].dest;
      if (lx === 0) ctx.moveTo(top.x, top.y); else ctx.lineTo(top.x, top.y);
    }
    ctx.stroke();
    state.frame = requestAnimationFrame(function (next) { paint(state, next); });
  }

  function mount(target, countryCode, options) {
    if (!target || !target.appendChild) throw new TypeError("MCFE: target must be a DOM element");
    var code = String(countryCode || "ma").toLowerCase();
    if (!/^[a-z]{2}$/.test(code)) throw new TypeError("MCFE: expected a two-letter country code");
    addStyles();
    destroy(target);
    var opts = options || {};
    var width = Math.max(1, Number(opts.width) || target.clientWidth || 38);
    var height = Math.max(1, Number(opts.height) || target.clientHeight || 24);
    var wrapper = document.createElement("span");
    wrapper.className = "mcfe-flag";
    wrapper.style.width = width + "px";
    wrapper.style.height = height + "px";
    wrapper.setAttribute("role", "img");
    wrapper.setAttribute("aria-label", opts.label || ("Flag " + code.toUpperCase()));
    target.appendChild(wrapper);

    if (code === "ma") {
      wrapper.innerHTML = originalMoroccoSVG();
      active.set(wrapper, { running: true, nativeSvg: true });
      return wrapper;
    }

    var canvas = document.createElement("canvas");
    var dpr = Math.min(2, global.devicePixelRatio || 1);
    canvas.width = Math.round(width * dpr);
    canvas.height = Math.round(height * dpr);
    canvas.style.width = width + "px";
    canvas.style.height = height + "px";
    var ctx = canvas.getContext("2d", { alpha: true });
    if (!ctx) { wrapper.remove(); throw new Error("MCFE: 2D canvas is unavailable"); }
    wrapper.appendChild(canvas);
    var state = { canvas: canvas, ctx: ctx, running: true, startedAt: performance.now(), frame: 0, image: null };
    active.set(wrapper, state);
    imageFromSvg(makeSourceSvg(code)).then(function (image) {
      if (!state.running) return;
      state.image = image;
      state.startedAt = performance.now();
      state.frame = requestAnimationFrame(function (now) { paint(state, now); });
    }).catch(function (error) {
      state.running = false;
      wrapper.setAttribute("data-error", "true");
      if (global.console && console.error) console.error(error);
    });
    return wrapper;
  }

  function destroy(target) {
    if (!target) return;
    var wrappers = target.classList && target.classList.contains("mcfe-flag")
      ? [target] : target.querySelectorAll ? Array.prototype.slice.call(target.querySelectorAll(".mcfe-flag")) : [];
    wrappers.forEach(function (wrapper) {
      var state = active.get(wrapper);
      if (state) {
        state.running = false;
        if (state.frame) cancelAnimationFrame(state.frame);
        active.delete(wrapper);
      }
      wrapper.remove();
    });
  }

  function setMotion(target, enabled) {
    var wrappers = target && target.classList && target.classList.contains("mcfe-flag")
      ? [target] : target && target.querySelectorAll
        ? Array.prototype.slice.call(target.querySelectorAll(".mcfe-flag")) : [];
    wrappers.forEach(function (wrapper) {
      var state = active.get(wrapper);
      if (!state || state.nativeSvg) {
        if (state && state.nativeSvg && !enabled) wrapper.querySelectorAll("animate,animateTransform").forEach(function (node) { node.pauseAnimations && node.pauseAnimations(); });
        if (state && state.nativeSvg && enabled) wrapper.querySelectorAll("animate,animateTransform").forEach(function (node) { node.unpauseAnimations && node.unpauseAnimations(); });
        return;
      }
      if (enabled && !state.running) {
        state.running = true;
        state.startedAt = performance.now();
        state.frame = requestAnimationFrame(function (now) { paint(state, now); });
      } else if (!enabled && state.running) {
        state.running = false;
        if (state.frame) cancelAnimationFrame(state.frame);
      }
    });
    return wrappers.length > 0;
  }

  global.MonolithClothFlagEngine = Object.freeze({
    version: "1.0.0",
    cycleMs: CYCLE_MS,
    mount: mount,
    setMotion: setMotion,
    destroy: destroy
  });
})(window);
