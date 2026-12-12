
/**
 * MONOLITH Notification Visibility Controller
 *
 * Central visibility policy for the original notification network icon.
 *
 * Security model:
 * - Default Deny.
 * - "chats" is the only initially authorized surface.
 * - New surfaces require explicit authorization through allow().
 * - Authorization does not activate a surface.
 * - No user-facing UI is created or modified.
 *
 * Integration:
 * NotificationVisibility.activate("chats");
 * NotificationVisibility.allow("new_dashboard");
 * NotificationVisibility.revoke("new_dashboard");
 */

(function (window, document) {
  "use strict";

  const TARGET_ID = "monolithNotificationIcon";

  const authorizedSurfaces = new Set(["chats"]);

  let activeSurface = null;

  function getTarget() {
    return document.getElementById(TARGET_ID);
  }

  function getInitialSurface() {
    const activeView = document.querySelector(".view.active");

    if (!activeView) return null;

    if (activeView.id === "chatsView") {
      return "chats";
    }

    return activeView.id || null;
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

  const controller = Object.freeze({

    allow(surfaceId) {
      if (
        typeof surfaceId !== "string" ||
        !surfaceId.trim()
      ) return false;

      authorizedSurfaces.add(surfaceId.trim());

      return syncVisibility();
    },

    revoke(surfaceId) {
      if (
        typeof surfaceId !== "string" ||
        !surfaceId.trim()
      ) return false;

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

    refresh: syncVisibility
  });

  Object.defineProperty(window, "NotificationVisibility", {
    value: controller,
    configurable: false,
    enumerable: false,
    writable: false
  });

  function initialize() {
    activeSurface = getInitialSurface();
    syncVisibility();
  }

  if (document.readyState === "loading") {
    document.addEventListener(
      "DOMContentLoaded",
      initialize,
      { once: true }
    );
  } else {
    initialize();
  }

})(window, document);
