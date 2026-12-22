/*!
 * MONOLITH Universal Flag Renderer
 * One renderer for every bundled country SVG.
 * Source of truth: ./flags/4x3/<iso2>.svg
 * No FlagMeister, country-specific artwork, remote fetch, or per-country engine.
 */
(function (global) {
  "use strict";

  if (global.MonolithFlagEngine) return;

  var SVG_NS = "http://www.w3.org/2000/svg";
  var XLINK_NS = "http://www.w3.org/1999/xlink";
  var COUNTER = 0;
  var SELECTOR = "svg.mufe-flag";

  var WAVE = [
    "M8 2.4 Q11 2.83 14 3.54 Q17 4.20 20 4.56 Q23 4.64 26 4.42 Q30 4.08 33.2 4 L33.2 20 Q30 20.08 26 20.42 Q23 20.64 20 20.56 Q17 20.20 14 19.54 Q11 18.83 8 18.4 Z",
    "M8 4 Q11 3.21 14 2.88 Q17 3.00 20 3.42 Q23 3.88 26 4.17 Q30 4.19 33.2 4 L33.2 20 Q30 20.19 26 20.17 Q23 19.88 20 19.42 Q17 19.00 14 18.88 Q11 19.21 8 20 Z",
    "M8 5.6 Q11 5.17 14 4.46 Q17 3.80 20 3.41 Q23 3.36 26 3.58 Q30 3.92 33.2 4 L33.2 20 Q30 19.92 26 19.58 Q23 19.36 20 19.41 Q17 19.80 14 20.46 Q11 21.17 8 21.6 Z",
    "M8 4 Q11 4.79 14 5.12 Q17 5.00 20 4.58 Q23 4.12 26 3.83 Q30 3.81 33.2 4 L33.2 20 Q30 19.81 26 19.83 Q23 20.12 20 20.58 Q17 21.00 14 21.12 Q11 20.79 8 20 Z",
    "M8 2.4 Q11 2.83 14 3.54 Q17 4.20 20 4.56 Q23 4.64 26 4.42 Q30 4.08 33.2 4 L33.2 20 Q30 20.08 26 20.42 Q23 20.64 20 20.56 Q17 20.20 14 19.54 Q11 18.83 8 18.4 Z"
  ].join(";");

  function normalizeCode(value) {
    var code = String(value || "").trim().toLowerCase();
    return /^[a-z]{2}$/.test(code) ? code : "";
  }

  function svgNode(name, attrs) {
    var node = document.createElementNS(SVG_NS, name);
    Object.keys(attrs || {}).forEach(function (key) {
      node.setAttribute(key, attrs[key]);
    });
    return node;
  }

  function append(parent, name, attrs) {
    var node = svgNode(name, attrs);
    parent.appendChild(node);
    return node;
  }

  function makeSvg(code, options) {
    var opts = options || {};
    var id = "mufe-" + (++COUNTER);
    var visible = opts.visible !== false;
    var svg = svgNode("svg", {
      "class": "mufe-flag",
      "viewBox": "0 0 38 24",
      "preserveAspectRatio": "xMidYMid meet",
      "role": "img",
      "aria-label": opts.label || (code ? "Flag " + code.toUpperCase() : "Unknown country flag"),
      "focusable": "false"
    });

    svg.dataset.country = code || "";
    svg.dataset.loaded = visible && code ? "false" : "true";
    svg.style.width = (Number(opts.width) > 0 ? Number(opts.width) : 32) + "px";
    svg.style.height = (Number(opts.height) > 0 ? Number(opts.height) : 20) + "px";
    svg.style.display = "block";
    svg.style.overflow = "visible";

    var defs = append(svg, "defs");
    var gold = append(defs, "linearGradient", {
      id: id + "-gold", x1: "0", y1: "0", x2: "1", y2: "0"
    });
    append(gold, "stop", { offset: "0%", "stop-color": "#fef3c7" });
    append(gold, "stop", { offset: "45%", "stop-color": "#fbbf24" });
    append(gold, "stop", { offset: "100%", "stop-color": "#b45309" });

    var ball = append(defs, "radialGradient", {
      id: id + "-ball", cx: "35%", cy: "30%", r: "70%"
    });
    append(ball, "stop", { offset: "0%", "stop-color": "#fef9c3" });
    append(ball, "stop", { offset: "45%", "stop-color": "#fbbf24" });
    append(ball, "stop", { offset: "100%", "stop-color": "#92400e" });

    var clip = append(defs, "clipPath", {
      id: id + "-cloth", clipPathUnits: "userSpaceOnUse"
    });
    var animatedClip = append(clip, "path", { d: WAVE.split(";")[0] });
    var clipAnimation = append(animatedClip, "animate", {
      attributeName: "d",
      dur: "2.6s",
      begin: "-1.4s",
      repeatCount: "indefinite",
      calcMode: "spline",
      keyTimes: "0;0.25;0.5;0.75;1",
      keySplines: "0.4 0 0.6 1;0.4 0 0.6 1;0.4 0 0.6 1;0.4 0 0.6 1",
      values: WAVE
    });
    clipAnimation.setAttribute("values", WAVE);

    if (visible && code) {
      var image = append(svg, "image", {
        x: "8", y: "2.4", width: "25.2", height: "19.2",
        preserveAspectRatio: "none",
        href: "./flags/4x3/" + code + ".svg",
        "xlink:href": "./flags/4x3/" + code + ".svg",
        "clip-path": "url(#" + id + "-cloth)"
      });

      image.addEventListener("load", function () {
        svg.dataset.loaded = "true";
      }, { once: true });

      image.addEventListener("error", function () {
        svg.dataset.loaded = "false";
        svg.dataset.error = "asset-unavailable";
        image.remove();
        append(svg, "rect", {
          x: "8", y: "2.4", width: "25.2", height: "19.2",
          fill: "#ffffff", stroke: "#64748b", "stroke-width": ".35",
          "clip-path": "url(#" + id + "-cloth)"
        });
        append(svg, "text", {
          x: "20.6", y: "14.1", "text-anchor": "middle",
          "font-family": "Arial,sans-serif", "font-size": "6.2",
          "font-weight": "700", fill: "#64748b"
        }).textContent = "!";
      }, { once: true });
    } else {
      append(svg, "rect", {
        x: "8", y: "2.4", width: "25.2", height: "19.2",
        fill: "#ffffff", "clip-path": "url(#" + id + "-cloth)"
      });
      if (!visible) svg.setAttribute("aria-label", "Flag hidden by user preference");
      if (!code) {
        append(svg, "text", {
          x: "20.6", y: "14.1", "text-anchor": "middle",
          "font-family": "Arial,sans-serif", "font-size": "6.2",
          "font-weight": "700", fill: "#64748b"
        }).textContent = "?";
      }
    }

    append(svg, "rect", {
      x: "33.2", y: "2.5", width: "1.6", height: "19.5", rx: ".8",
      fill: "url(#" + id + "-gold)"
    });
    append(svg, "circle", {
      cx: "34", cy: "2.2", r: "1.7", fill: "url(#" + id + "-ball)"
    });
    append(svg, "circle", {
      cx: "33.5", cy: "1.75", r: ".55", fill: "#ffffff", opacity: ".7"
    });
    var poleShine = append(svg, "rect", {
      x: "33.5", y: "4.5", width: ".55", height: "9", rx: ".28",
      fill: "#ffffff", opacity: ".5"
    });
    append(poleShine, "animate", {
      attributeName: "opacity", dur: "2.8s", begin: "-1.4s",
      repeatCount: "indefinite", values: "0.30;0.85;0.30",
      calcMode: "spline", keyTimes: "0;0.5;1",
      keySplines: "0.4 0 0.6 1;0.4 0 0.6 1"
    });

    var highlight = append(svg, "path", {
      d: WAVE.split(";")[0], fill: "none",
      stroke: "#ffffff", "stroke-width": ".45", opacity: ".30",
      "pointer-events": "none"
    });
    append(highlight, "animate", {
      attributeName: "d", dur: "2.6s", begin: "-1.4s",
      repeatCount: "indefinite", calcMode: "spline",
      keyTimes: "0;0.25;0.5;0.75;1",
      keySplines: "0.4 0 0.6 1;0.4 0 0.6 1;0.4 0 0.6 1;0.4 0 0.6 1",
      values: WAVE
    });

    if (opts.motion === false && typeof svg.pauseAnimations === "function") {
      svg.pauseAnimations();
    }
    return svg;
  }

  function mount(target, countryCode, options) {
    if (!target || typeof target.replaceChildren !== "function") {
      throw new TypeError("MUFE: mount target must be a DOM element.");
    }
    var code = normalizeCode(countryCode);
    var svg = makeSvg(code, options);
    target.replaceChildren(svg);
    return svg;
  }

  function setMotion(target, enabled) {
    if (!target) return 0;
    var flags = target.matches && target.matches(SELECTOR)
      ? [target]
      : target.querySelectorAll ? target.querySelectorAll(SELECTOR) : [];
    Array.prototype.forEach.call(flags, function (flag) {
      if (enabled && typeof flag.unpauseAnimations === "function") flag.unpauseAnimations();
      if (!enabled && typeof flag.pauseAnimations === "function") flag.pauseAnimations();
    });
    return flags.length;
  }

  function destroy(target) {
    if (!target) return;
    if (target.matches && target.matches(SELECTOR)) {
      target.remove();
      return;
    }
    if (target.querySelectorAll) {
      Array.prototype.forEach.call(target.querySelectorAll(SELECTOR), function (flag) {
        flag.remove();
      });
    }
  }

  global.MonolithFlagEngine = Object.freeze({
    version: "2.0.0",
    sourceDirectory: "./flags/4x3/",
    mount: mount,
    setMotion: setMotion,
    destroy: destroy
  });
})(window);
