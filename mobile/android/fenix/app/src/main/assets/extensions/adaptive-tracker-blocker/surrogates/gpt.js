(function () {
  "use strict";
  function noop() {}

  function createSlot() {
    var slot = {
      addService: function () { return slot; },
      setTargeting: function () { return slot; },
      clearTargeting: function () { return slot; },
      setCollapseEmptyDiv: function () { return slot; },
      setClickUrl: function () { return slot; },
      setCategoryExclusion: function () { return slot; },
      defineSizeMapping: function () { return slot; },
      getSlotElementId: function () { return ""; },
      getAdUnitPath: function () { return ""; },
      getTargeting: function () { return []; },
      getTargetingKeys: function () { return []; },
      getSizes: function () { return []; },
      set: function () { return slot; }
    };
    return slot;
  }

  function createSizeMapping() {
    var builder = {
      addSize: function () { return builder; },
      build: function () { return []; }
    };
    return builder;
  }

  var service = {
    enableSingleRequest: noop,
    enableAsyncRendering: noop,
    enableSyncRendering: noop,
    collapseEmptyDivs: noop,
    disableInitialLoad: noop,
    enableLazyLoad: noop,
    enableVideoAds: noop,
    refresh: noop,
    clear: noop,
    clearTargeting: noop,
    setTargeting: function () { return service; },
    getTargeting: function () { return []; },
    getTargetingKeys: function () { return []; },
    setCentering: noop,
    setCookieOptions: function () { return service; },
    setPrivacySettings: function () { return service; },
    setRequestNonPersonalizedAds: function () { return service; },
    setForceSafeFrame: function () { return service; },
    setSafeFrameConfig: function () { return service; },
    setPublisherProvidedId: function () { return service; },
    setLocation: function () { return service; },
    addEventListener: function () { return service; },
    removeEventListener: function () { return service; },
    getSlots: function () { return []; },
    display: noop,
    isInitialLoadDisabled: function () { return true; },
    isSRA: function () { return false; }
  };

  var existing = window.googletag && typeof window.googletag === "object" ? window.googletag : {};
  var pendingCmd = Array.isArray(existing.cmd) ? existing.cmd.slice() : [];

  var gt = existing;
  gt.apiReady = true;
  gt.pubadsReady = true;
  gt.pubads = function () { return service; };
  gt.companionAds = function () { return service; };
  gt.content = function () { return service; };
  gt.defineSlot = createSlot;
  gt.defineOutOfPageSlot = createSlot;
  gt.sizeMapping = createSizeMapping;
  gt.enableServices = noop;
  gt.display = noop;
  gt.destroySlots = function () { return true; };
  gt.setConfig = noop;
  gt.getConfig = function () { return null; };
  gt.openConsole = noop;
  gt.getVersion = function () { return "0"; };
  gt.enums = gt.enums || { OutOfPageFormat: {} };
  gt.cmd = {
    push: function (fn) {
      if (typeof fn === "function") {
        try {
          fn();
        } catch (_err) {
          // Ignore callback errors in surrogate.
        }
      }
      return 0;
    }
  };

  window.googletag = gt;
  for (var i = 0; i < pendingCmd.length; i++) {
    gt.cmd.push(pendingCmd[i]);
  }
})();
