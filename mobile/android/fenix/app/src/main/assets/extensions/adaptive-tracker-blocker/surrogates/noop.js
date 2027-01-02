(function () {
  "use strict";
  function noop() {}

  if (!window.analytics || typeof window.analytics !== "object") {
    window.analytics = {
      initialized: true,
      track: noop,
      page: noop,
      identify: noop,
      group: noop,
      alias: noop,
      load: noop,
      ready: function (fn) {
        if (typeof fn === "function") {
          try {
            setTimeout(fn, 0);
          } catch (_err) {
            // Ignore callback errors in surrogate.
          }
        }
      }
    };
  }

  if (!window.optimizely || typeof window.optimizely.push !== "function") {
    window.optimizely = { push: noop };
  }

  if (!window.uetq || typeof window.uetq.push !== "function") {
    window.uetq = { push: noop };
  }

  if (typeof window.hj !== "function") {
    window.hj = noop;
  }
})();
