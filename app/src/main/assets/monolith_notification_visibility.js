
/**
 * MONOLITH Notification Visibility Controller
 *
 * Default Deny visibility manager for the original notification icon.
 *
 * Default authorization:
 * - chats only.
 *
 * Future integration:
 * - allow("new_dashboard")
 * - revoke("new_dashboard")
 * - activate("new_dashboard")
 *
 * The controller watches active .view elements automatically.
 * It creates no user-facing UI and does not modify the icon design.
 */

(function (window, document) {
  "use strict";

  const TARGET_ID = "monolithNotificationIcon";
  const authorizedSurfaces = new Set(["chats"]);

  let activeSurface = null;
  let observer = null;

  function getTarget() {
    return document.getElementById(TARGET_ID);
  }

  function getActiveSurface() {
    const activeView = document.querySelector(".view.active");

    if (!activeView) return null;

    if (activeView.id === "chatsView") return "chats";

    return activeView.dataset.notificationSurface ||
      activeView.id ||
      null;
  }

  function syncVisibility() {
    const target = getTarget();
    if (!target) return false;

    const visible =
      activeSurface !== null &&
      authorizedSurfaces.has(activeSurface);

    target.hidden = !visible;
    target.style.visibility = visible ? "visible" : "hidden";
    target.style.pointerEvents = visible ? "auto" : "none";

    return visible;
  }

  function refreshActiveSurface() {
    activeSurface = getActiveSurface();
    return syncVisibility();
  }

  function startWatching() {
    refreshActiveSurface();

    if (observer) observer.disconnect();

    observer = new MutationObserver(function (mutations) {
      const viewChanged = mutations.some(function (mutation) {
        return mutation.type === "attributes" &&
          mutation.attributeName === "class" &&
          mutation.target.classList.contains("view");
      });

      if (viewChanged) refreshActiveSurface();
    });

    observer.observe(document.documentElement, {
      subtree: true,
      attributes: true,
      attributeFilter: ["class"]
    });
  }

  const controller = Object.freeze({
    allow(surfaceId) {
      if (typeof surfaceId !== "string" || !surfaceId.trim()) {
        return false;
      }

      authorizedSurfaces.add(surfaceId.trim());
      return syncVisibility();
    },

    revoke(surfaceId) {
      if (typeof surfaceId !== "string" || !surfaceId.trim()) {
        return false;
      }

      authorizedSurfaces.delete(surfaceId.trim());
      return syncVisibility();
    },

    activate(surfaceId) {
      activeSurface =
        typeof surfaceId === "string" && surfaceId.trim()
          ? surfaceId.trim()
          : null;

      return syncVisibility();
    },

    isVisible() {
      const target = getTarget();

      return !!(
        target &&
        !target.hidden &&
        target.style.visibility !== "hidden" &&
        activeSurface !== null &&
        authorizedSurfaces.has(activeSurface)
      );
    },

    refresh: refreshActiveSurface
  });

  Object.defineProperty(window, "NotificationVisibility", {
    value: controller,
    configurable: false,
    enumerable: false,
    writable: false
  });

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", startWatching, {
      once: true
    });
  } else {
    startWatching();
  }

})(window, document);
