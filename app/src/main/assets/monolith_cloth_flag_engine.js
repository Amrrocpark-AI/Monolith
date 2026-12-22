/*!
 * MONOLITH Cloth Flag Engine
 * Universal MONOLITH cloth motion: country SVGs are artwork data, never separate motion implementations.
 * Local-only: consumes FlagMeister's inline SVG data; never fetches flag assets.
 */
(function (global) {
  "use strict";

  if (global.MonolithClothFlagEngine) return;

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

  function makeSourceSvg(code) {
    var tag = "flag-" + code;
    if (!global.customElements || !global.customElements.get(tag)) {
      throw new Error("MCFE: missing local FlagMeister element " + tag);
    }
    var element = document.createElement(tag);
    var markup = element.svg();
    if (typeof markup !== "string" || !/<svg\b/i.test(markup)) {
      throw new Error("MCFE: FlagMeister did not return inline SVG for " + code);
    }

    var svgDocument = new DOMParser().parseFromString(markup, "image/svg+xml");
    var svgRoot = svgDocument.documentElement;
    if (!svgRoot || svgRoot.localName !== "svg" || svgDocument.querySelector("parsererror")) {
      throw new Error("MCFE: invalid SVG markup for " + code);
    }
    var viewBox = (svgRoot.getAttribute("viewBox") || "0 0 640 480").trim().split(/[\s,]+/).map(Number);
    if (viewBox.length === 4 && viewBox[2] > 0 && viewBox[3] > 0) {
      // Give the SVG image a natural size matching its viewBox; avoids browser-default 300x150 letterboxing.
      svgRoot.setAttribute("width", String(viewBox[2]));
      svgRoot.setAttribute("height", String(viewBox[3]));
    }
    return new XMLSerializer().serializeToString(svgRoot);
  }

  function imageFromSvg(markup) {
    return new Promise(function (resolve, reject) {
      var image = new Image();
      image.onload = function () {
        if (!(image.naturalWidth > 0 && image.naturalHeight > 0)) {
          reject(new Error("MCFE: SVG decoded without intrinsic dimensions"));
          return;
        }
        resolve(image);
      };
      image.onerror = function () {
        reject(new Error("MCFE: SVG rasterization failed"));
      };
      // FlagMeister itself uses an inline data URI for WebView compatibility.
      // Keep SVG decoding local and deterministic; no Blob URL lifecycle is needed.
      image.src = "data:image/svg+xml;charset=utf-8," + encodeURIComponent(markup);
    });
  }

  // Canonical cloth profile sampled from the original MONOLITH Morocco keyframes.
  // It is normalized and applied identically to every country's SVG artwork.
  var WAVE_X = [0, .1190, .2381, .3571, .4762, .5952, .7143, .8730, 1];
  // Each row stores the original quadratic control/end-point offsets in viewBox units.
  var WAVE_KEYS = [
    [-1.6, -1.17, -.46, .20, .56, .64, .42, .08, 0],
    [0, -.79, -1.12, -1, -.58, -.12, .17, .19, 0],
    [1.6, 1.17, .46, -.20, -.59, -.64, -.42, -.08, 0],
    [0, .79, 1.12, 1, .58, .12, -.17, -.19, 0],
    [-1.6, -1.17, -.46, .20, .56, .64, .42, .08, 0]
  ];

  function cubicBezier(t, p1, p2) {
    var u = 1 - t;
    return 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t;
  }

  function originalEase(t) {
    var low = 0, high = 1, guess = t;
    for (var i = 0; i < 14; i++) {
      guess = (low + high) * .5;
      if (cubicBezier(guess, .4, .6) < t) low = guess;
      else high = guess;
    }
    return cubicBezier(guess, 0, 1);
  }

  function sampleClothDisplacement(nx, motionSegment, motionProgress) {
    // Time and space are independent dimensions:
    // motionSegment selects two temporal keyframes; spatialSegment selects
    // the quadratic curve section across the flag's width.
    var spatialSegment = 0;
    while (spatialSegment < 3 && nx > WAVE_X[(spatialSegment + 1) * 2]) {
      spatialSegment++;
    }
    var start = spatialSegment * 2;
    var span = WAVE_X[start + 2] - WAVE_X[start];
    var t = span > 0 ? Math.max(0, Math.min(1, (nx - WAVE_X[start]) / span)) : 0;
    var from = WAVE_KEYS[motionSegment];
    var to = WAVE_KEYS[motionSegment + 1];
    var a = from[start] * (1 - motionProgress) + to[start] * motionProgress;
    var b = from[start + 1] * (1 - motionProgress) + to[start + 1] * motionProgress;
    var c = from[start + 2] * (1 - motionProgress) + to[start + 2] * motionProgress;
    var u = 1 - t;
    return u * u * a + 2 * u * t * b + t * t * c;
  }

  function point(x, y, segment, local, width, height) {
    var nx = x / width;
    var displacement = sampleClothDisplacement(nx, segment, local);
    return { x: x, y: y + displacement * height / 24 };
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
    if (!state.running || !state.image) return;
    var canvas = state.canvas, ctx = state.ctx, image = state.image;
    var w = canvas.width, h = canvas.height;
    var phase = ((state.phaseOffset + timestamp - state.startedAt) % CYCLE_MS) / CYCLE_MS;
    var framePosition = phase * 4;
    var motionSegment = Math.min(3, Math.floor(framePosition));
    var motionProgress = originalEase(framePosition - motionSegment);
    if (!(image.naturalWidth > 0 && image.naturalHeight > 0 && w > 0 && h > 0)) {
      state.running = false;
      state.wrapper.setAttribute("data-error", "true");
      state.wrapper.setAttribute("data-error-reason", "invalid-source-or-canvas-dimensions");
      return;
    }
    ctx.clearRect(0, 0, w, h);
    var rows = GRID_Y, cols = GRID_X;
    var meshSignature = 0;
    var meshPeak = 0;
    var nodes = [];
    for (var y = 0; y <= rows; y++) {
      nodes[y] = [];
      for (var x = 0; x <= cols; x++) {
        var sx = image.width * x / cols;
        var sy = image.height * y / rows;
        var dx = w * x / cols;
        var dy = h * y / rows;
        var destination = point(dx, dy, motionSegment, motionProgress, w, h);
        var displacement = destination.y - dy;
        meshSignature += displacement * (1 + x * 0.17 + y * 0.11);
        meshPeak = Math.max(meshPeak, Math.abs(displacement));
        nodes[y][x] = { source: { x: sx, y: sy }, dest: destination };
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
    state.meshSignature = meshSignature;
    state.meshPeak = meshPeak;
    state.motionSegment = motionSegment;
    state.motionProgress = motionProgress;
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

  function fingerprint(value) {
    var hash = 2166136261;
    for (var i = 0; i < value.length; i++) hash = Math.imul(hash ^ value.charCodeAt(i), 16777619);
    return (hash >>> 0).toString(16);
  }

  function getDiagnostics(target) {
    var wrapper = target && target.classList && target.classList.contains("mcfe-flag")
      ? target : target && target.querySelector ? target.querySelector(".mcfe-flag") : null;
    var state = wrapper && active.get(wrapper);
    if (!state) return null;
    return {
      sourceFingerprint: state.sourceFingerprint,
      imageWidth: state.image ? state.image.naturalWidth : 0,
      imageHeight: state.image ? state.image.naturalHeight : 0,
      canvasWidth: state.canvas.width, canvasHeight: state.canvas.height,
      meshSignature: state.meshSignature, meshPeak: state.meshPeak,
      motionSegment: state.motionSegment, motionProgress: state.motionProgress,
      error: wrapper.getAttribute("data-error-reason") || null
    };
  }

  function mount(target, countryCode, options) {
    if (!target || !target.appendChild) throw new TypeError("MCFE: target must be a DOM element");
    var code = String(countryCode || "ma").toLowerCase();
    if (!/^[a-z]{2}$/.test(code)) throw new TypeError("MCFE: expected a two-letter country code");
    var sourceSvg = makeSourceSvg(code);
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

    var canvas = document.createElement("canvas");
    var dpr = Math.min(2, global.devicePixelRatio || 1);
    canvas.width = Math.round(width * dpr);
    canvas.height = Math.round(height * dpr);
    canvas.style.width = width + "px";
    canvas.style.height = height + "px";
    var ctx = canvas.getContext("2d", { alpha: true });
    if (!ctx) { wrapper.remove(); throw new Error("MCFE: 2D canvas is unavailable"); }
    wrapper.appendChild(canvas);
    var state = {
      wrapper: wrapper, canvas: canvas, ctx: ctx, running: true,
      startedAt: performance.now(), phaseOffset: 1400, frame: 0, image: null,
      sourceFingerprint: fingerprint(sourceSvg), meshSignature: null, meshPeak: 0,
      motionSegment: null, motionProgress: null
    };
    active.set(wrapper, state);
    imageFromSvg(sourceSvg).then(function (image) {
      if (!active.has(wrapper) || active.get(wrapper) !== state) return;
      state.image = image;
      if (state.running) {
        state.frame = requestAnimationFrame(function (now) { paint(state, now); });
      }
    }).catch(function (error) {
      state.running = false;
      wrapper.setAttribute("data-error", "true");
      wrapper.setAttribute("data-error-reason", error && error.message ? error.message : "unknown-svg-render-error");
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
      if (!state) return;
      if (enabled && !state.running) {
        state.running = true;
        state.startedAt = performance.now();
        state.frame = requestAnimationFrame(function (now) { paint(state, now); });
      } else if (!enabled && state.running) {
        state.phaseOffset = (state.phaseOffset + performance.now() - state.startedAt) % CYCLE_MS;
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
    getDiagnostics: getDiagnostics,
    destroy: destroy
  });
})(window);
