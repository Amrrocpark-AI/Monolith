/*!
 * MONOLITH Universal Flag Engine (MUFE)
 * Version: 1.0.0
 * Purpose: Local FlagMeister SVG rendering + reusable flag motion layer.
 * Dependency: elements.flagmeister.min.js must load before this file.
 * Offline policy: detail="9999" prevents the FlagMeister detail-fetch observer.
 */
(function (global) {
  "use strict";

  if (global.MonolithFlagEngine) return;

  var STYLE_ID = "monolith-universal-flag-engine-styles";
  var COUNTRY_CODE = /^[a-z]{2}$/;
  var FLAG_SOURCE_ALIASES = Object.freeze({
    bv: "no", // Bouvet Island uses the Norwegian flag.
    hm: "au"  // Heard Island and McDonald Islands use the Australian flag.
  });

  function ensureStyles() {
    if (document.getElementById(STYLE_ID)) return;

    var style = document.createElement("style");
    style.id = STYLE_ID;
    style.textContent = [
      ".mufe-flag{",
      "  position:relative;display:inline-block;vertical-align:middle;",
      "  overflow:hidden;isolation:isolate;perspective:420px;",
      "  border-radius:1px;line-height:0;flex:none;",
      "  background:transparent;",
      "  box-shadow:0 1px 3px rgba(0,0,0,.18);",
      "}",
      ".mufe-flag__source{",
      "  display:block;width:100%;height:100%;",
      "  transform-origin:0% 50%;",
      "  animation:mufe-flag-wave 2.6s ease-in-out infinite;",
      "  will-change:transform,filter;",
      "}",
      ".mufe-flag__source img{",
      "  display:block;width:100%;height:100%;object-fit:fill;",
      "}",
      ".mufe-flag__sheen{",
      "  position:absolute;inset:0;z-index:2;pointer-events:none;",
      "  background:linear-gradient(105deg,rgba(255,255,255,.22) 0%,",
      "    rgba(255,255,255,0) 24%,rgba(0,0,0,.10) 52%,",
      "    rgba(255,255,255,.18) 74%,rgba(255,255,255,0) 100%);",
      "  background-size:220% 100%;",
      "  animation:mufe-flag-sheen 2.6s ease-in-out infinite;",
      "  mix-blend-mode:soft-light;",
      "}",
      ".mufe-flag__shade{",
      "  position:absolute;inset:0;z-index:1;pointer-events:none;",
      "  background:linear-gradient(90deg,rgba(0,0,0,.13),transparent 22%,",
      "    rgba(255,255,255,.12) 48%,transparent 76%,rgba(0,0,0,.10));",
      "}",
      ".mufe-flag[data-motion='off'] .mufe-flag__source,",
      ".mufe-flag[data-motion='off'] .mufe-flag__sheen{animation:none;}",
      "@keyframes mufe-flag-wave{",
      "  0%,100%{transform:perspective(420px) rotateY(-5deg) skewY(.5deg) scaleX(.985);filter:brightness(.98);}",
      "  25%{transform:perspective(420px) rotateY(3deg) skewY(-.7deg) scaleX(1);filter:brightness(1.035);}",
      "  50%{transform:perspective(420px) rotateY(7deg) skewY(.4deg) scaleX(.975);filter:brightness(.97);}",
      "  75%{transform:perspective(420px) rotateY(-2deg) skewY(-.5deg) scaleX(1);filter:brightness(1.025);}",
      "}",
      "@keyframes mufe-flag-sheen{",
      "  0%{background-position:120% 0;opacity:.35;}",
      "  50%{background-position:0% 0;opacity:.8;}",
      "  100%{background-position:-120% 0;opacity:.35;}",
      "}",
      "@media(prefers-reduced-motion:reduce){",
      "  .mufe-flag__source,.mufe-flag__sheen{animation:none!important;}",
      "}",
      "@media print{.mufe-flag__source,.mufe-flag__sheen{animation:none!important;}}"
    ].join("\n");

    (document.head || document.documentElement).appendChild(style);
  }

  function normalizeCode(code) {
    var value = String(code || "").trim().toLowerCase();
    if (!COUNTRY_CODE.test(value)) {
      throw new TypeError("MUFE: country code must be a two-letter ISO code, for example 'ma'.");
    }
    return value;
  }

  function resolveSourceCode(code) {
    var normalized = normalizeCode(code);
    return FLAG_SOURCE_ALIASES[normalized] || normalized;
  }

  function makeFlag(code, options) {
    var tagName = "flag-" + resolveSourceCode(code);
    if (!global.customElements || !global.customElements.get(tagName)) {
      throw new Error("MUFE: " + tagName + " is unavailable. Load elements.flagmeister.min.js before MUFE.");
    }

    var opts = options || {};
    var width = Number(opts.width) > 0 ? Number(opts.width) : 38;
    var height = Number(opts.height) > 0 ? Number(opts.height) : 24;
    var wrapper = document.createElement("span");
    var source = document.createElement(tagName);
    var sheen = document.createElement("span");
    var shade = document.createElement("span");

    wrapper.className = "mufe-flag" + (opts.className ? " " + String(opts.className) : "");
    wrapper.dataset.country = code;
    wrapper.dataset.motion = opts.motion === false ? "off" : "on";
    wrapper.setAttribute("role", "img");
    wrapper.setAttribute("aria-label", opts.label || ("Flag: " + code.toUpperCase()));
    if (opts.title) wrapper.title = String(opts.title);
    wrapper.style.width = width + "px";
    wrapper.style.height = height + "px";

    source.className = "mufe-flag__source";
    source.setAttribute("detail", "9999");
    source.setAttribute("aria-hidden", "true");

    sheen.className = "mufe-flag__sheen";
    shade.className = "mufe-flag__shade";
    sheen.setAttribute("aria-hidden", "true");
    shade.setAttribute("aria-hidden", "true");

    wrapper.appendChild(source);
    wrapper.appendChild(shade);
    wrapper.appendChild(sheen);
    return wrapper;
  }

  function mount(target, countryCode, options) {
    if (!target || typeof target.replaceChildren !== "function") {
      throw new TypeError("MUFE: mount target must be a DOM element.");
    }
    ensureStyles();
    var code = normalizeCode(countryCode);
    var flag = makeFlag(code, options);
    target.replaceChildren(flag);
    return flag;
  }

  function setCountry(flagOrContainer, countryCode, options) {
    if (!flagOrContainer || !flagOrContainer.ownerDocument) {
      throw new TypeError("MUFE: expected an existing flag or container element.");
    }
    var target = flagOrContainer.classList.contains("mufe-flag")
      ? flagOrContainer.parentNode
      : flagOrContainer;
    if (!target) throw new Error("MUFE: the flag is not mounted in a container.");
    return mount(target, countryCode, options);
  }

  function setMotion(flagOrContainer, enabled) {
    if (!flagOrContainer) return false;
    var flags = flagOrContainer.classList &&
      flagOrContainer.classList.contains("mufe-flag")
      ? [flagOrContainer]
      : flagOrContainer.querySelectorAll
        ? flagOrContainer.querySelectorAll(".mufe-flag")
        : [];

    Array.prototype.forEach.call(flags, function (flag) {
      flag.dataset.motion = enabled ? "on" : "off";
    });
    return flags.length > 0;
  }

  function destroy(flagOrContainer) {
    if (!flagOrContainer) return;
    if (flagOrContainer.classList &&
        flagOrContainer.classList.contains("mufe-flag")) {
      flagOrContainer.remove();
      return;
    }
    if (flagOrContainer.querySelectorAll) {
      Array.prototype.forEach.call(
        flagOrContainer.querySelectorAll(".mufe-flag"),
        function (flag) { flag.remove(); }
      );
    }
  }

  global.MonolithFlagEngine = Object.freeze({
    version: "1.0.0",
    resolveSourceCode: resolveSourceCode,
    mount: mount,
    setCountry: setCountry,
    setMotion: setMotion,
    destroy: destroy
  });
})(window);
