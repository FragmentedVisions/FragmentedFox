(function () {
  "use strict";
  function noop() {}

  var existing = window.apstag && typeof window.apstag === "object" ? window.apstag : null;
  var pendingQ = existing && Array.isArray(existing._Q) ? existing._Q.slice() : [];

  function invokeCallback(cb) {
    if (typeof cb !== "function") {
      return;
    }
    setTimeout(function () {
      try {
        cb([]);
      } catch (_err) {
        // Ignore header-bidding callback errors in surrogate.
      }
    }, 0);
  }

  var apstag = {
    _gvSurrogate: true,
    _Q: [],
    init: noop,
    fetchBids: function (config, callback) {
      var cb = typeof config === "function" ? config : callback;
      invokeCallback(cb);
    },
    setDisplayBids: noop,
    targetingKeys: function () { return []; },
    renderImp: noop,
    debug: noop,
    dpa: noop,
    rpa: noop,
    upa: noop
  };

  window.apstag = apstag;

  for (var i = 0; i < pendingQ.length; i++) {
    var entry = pendingQ[i];
    if (!entry || typeof entry[0] !== "string") {
      continue;
    }
    var cmd = entry[0];
    var args = entry[1];
    if (cmd === "f") {
      apstag.fetchBids.apply(apstag, args && typeof args.length === "number" ? args : []);
    } else if (cmd === "i") {
      apstag.init.apply(apstag, args && typeof args.length === "number" ? args : []);
    }
  }
})();
