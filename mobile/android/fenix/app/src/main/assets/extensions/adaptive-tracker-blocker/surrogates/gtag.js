(function () {
  "use strict";
  function noop() {}
  function invokeCallback(fn) {
    if (typeof fn === "function") {
      try {
        setTimeout(fn, 0);
      } catch (_err) {
        // Ignore callback errors in surrogate.
      }
    }
  }

  function handleDataLayerItem(item) {
    if (!item || typeof item !== "object") {
      return;
    }
    if (typeof item.eventCallback === "function") {
      invokeCallback(item.eventCallback);
    }
    if (typeof item.event_callback === "function") {
      invokeCallback(item.event_callback);
    }
  }

  var existingLayer = Array.isArray(window.dataLayer) ? window.dataLayer : [];
  for (var i = 0; i < existingLayer.length; i++) {
    handleDataLayerItem(existingLayer[i]);
  }
  if (!existingLayer._gvSurrogate) {
    var origPush = existingLayer.push.bind(existingLayer);
    existingLayer.push = function () {
      for (var j = 0; j < arguments.length; j++) {
        handleDataLayerItem(arguments[j]);
      }
      return origPush.apply(existingLayer, arguments);
    };
    existingLayer._gvSurrogate = true;
  }
  window.dataLayer = existingLayer;

  if (typeof window.gtag !== "function") {
    window.gtag = function () {
      var last = arguments.length > 0 ? arguments[arguments.length - 1] : null;
      if (last && typeof last === "object") {
        invokeCallback(last.event_callback);
      }
    };
  }

  var gaName = typeof window.GoogleAnalyticsObject === "string" && window.GoogleAnalyticsObject
    ? window.GoogleAnalyticsObject
    : "ga";
  function gaStub() {
    var last = arguments.length > 0 ? arguments[arguments.length - 1] : null;
    if (typeof last === "function") {
      invokeCallback(last);
    } else if (last && typeof last === "object") {
      invokeCallback(last.hitCallback);
    }
  }
  gaStub.q = [];
  gaStub.l = Date.now();
  gaStub.getAll = function () {
    return [];
  };
  gaStub.getByName = function () {
    return null;
  };
  gaStub.create = noop;
  gaStub.loaded = true;
  if (typeof window[gaName] !== "function" || !window[gaName].loaded) {
    window[gaName] = gaStub;
  }
  if (typeof window.ga !== "function" || !window.ga.loaded) {
    window.ga = gaStub;
  }

  if (!window._gaq || !window._gaq._gvSurrogate) {
    window._gaq = {
      _gvSurrogate: true,
      push: function (entry) {
        if (typeof entry === "function") {
          invokeCallback(entry);
        }
        return 0;
      }
    };
  }

  if (!window.google_tag_manager || typeof window.google_tag_manager !== "object") {
    window.google_tag_manager = {};
  }
})();
