(function () {
  "use strict";
  function noop() {}

  window.google = window.google && typeof window.google === "object" ? window.google : {};
  if (window.google.ima && window.google.ima._gvSurrogate) {
    return;
  }

  function AdError(message) {
    this._message = message || "Ads blocked by GhostVision";
  }
  AdError.prototype.getMessage = function () { return this._message; };
  AdError.prototype.getErrorCode = function () { return 1005; };
  AdError.prototype.getVastErrorCode = function () { return 402; };
  AdError.prototype.getType = function () { return "adLoadError"; };
  AdError.prototype.getInnerError = function () { return null; };
  AdError.prototype.toString = function () { return this._message; };

  function AdErrorEvent(type, adError) {
    this.type = type || "adError";
    this._error = adError || new AdError();
  }
  AdErrorEvent.Type = { AD_ERROR: "adError" };
  AdErrorEvent.prototype.getError = function () { return this._error; };
  AdErrorEvent.prototype.getUserRequestContext = function () { return null; };

  var AdEvent = {
    Type: {
      AD_BREAK_READY: "adBreakReady",
      AD_BUFFERING: "adBuffering",
      AD_CAN_PLAY: "adCanPlay",
      AD_METADATA: "adMetadata",
      AD_PROGRESS: "adProgress",
      ALL_ADS_COMPLETED: "allAdsCompleted",
      CLICK: "click",
      COMPLETE: "complete",
      CONTENT_PAUSE_REQUESTED: "contentPauseRequested",
      CONTENT_RESUME_REQUESTED: "contentResumeRequested",
      DURATION_CHANGE: "durationChange",
      EXPANDED_CHANGED: "expandedChanged",
      FIRST_QUARTILE: "firstQuartile",
      IMPRESSION: "impression",
      INTERACTION: "interaction",
      LINEAR_CHANGED: "linearChanged",
      LOADED: "loaded",
      LOG: "log",
      MIDPOINT: "midpoint",
      PAUSED: "paused",
      RESUMED: "resumed",
      SKIPPABLE_STATE_CHANGED: "skippableStateChanged",
      SKIPPED: "skipped",
      STARTED: "started",
      THIRD_QUARTILE: "thirdQuartile",
      USER_CLOSE: "userClose",
      VOLUME_CHANGED: "volumeChanged",
      VOLUME_MUTED: "volumeMuted"
    }
  };

  var AdsManagerLoadedEvent = {
    Type: { ADS_MANAGER_LOADED: "adsManagerLoaded" }
  };

  function AdDisplayContainer() {}
  AdDisplayContainer.prototype.initialize = noop;
  AdDisplayContainer.prototype.destroy = noop;

  function AdsRenderingSettings() {
    this.restoreCustomPlaybackStateOnAdBreakComplete = true;
    this.enablePreloading = false;
  }

  function AdsRequest() {
    this.adTagUrl = "";
    this.adsResponse = "";
    this.linearAdSlotWidth = 0;
    this.linearAdSlotHeight = 0;
    this.nonLinearAdSlotWidth = 0;
    this.nonLinearAdSlotHeight = 0;
  }

  function AdsManager() {}
  AdsManager.prototype.init = noop;
  AdsManager.prototype.start = noop;
  AdsManager.prototype.stop = noop;
  AdsManager.prototype.pause = noop;
  AdsManager.prototype.resume = noop;
  AdsManager.prototype.skip = noop;
  AdsManager.prototype.resize = noop;
  AdsManager.prototype.destroy = noop;
  AdsManager.prototype.setVolume = noop;
  AdsManager.prototype.getVolume = function () { return 0; };
  AdsManager.prototype.addEventListener = noop;
  AdsManager.prototype.removeEventListener = noop;
  AdsManager.prototype.getCuePoints = function () { return []; };
  AdsManager.prototype.getRemainingTime = function () { return 0; };

  function AdsLoader() {
    this._listeners = {};
  }
  AdsLoader.prototype.getSettings = function () { return ima.settings; };
  AdsLoader.prototype.contentComplete = noop;
  AdsLoader.prototype.destroy = noop;
  AdsLoader.prototype.addEventListener = function (type, handler) {
    if (typeof handler !== "function") {
      return;
    }
    if (!this._listeners[type]) {
      this._listeners[type] = [];
    }
    this._listeners[type].push(handler);
  };
  AdsLoader.prototype.removeEventListener = function (type, handler) {
    var list = this._listeners[type];
    if (!list) {
      return;
    }
    var idx = list.indexOf(handler);
    if (idx >= 0) {
      list.splice(idx, 1);
    }
  };
  AdsLoader.prototype.requestAds = function () {
    var self = this;
    setTimeout(function () {
      var list = self._listeners[AdErrorEvent.Type.AD_ERROR];
      if (!list || list.length === 0) {
        return;
      }
      var evt = new AdErrorEvent(AdErrorEvent.Type.AD_ERROR, new AdError());
      var copy = list.slice();
      for (var i = 0; i < copy.length; i++) {
        try {
          copy[i](evt);
        } catch (_err) {
          // Ignore player listener errors in surrogate.
        }
      }
    }, 0);
  };

  var ima = {
    _gvSurrogate: true,
    VERSION: "3.0.0",
    ViewMode: { NORMAL: "normal", FULLSCREEN: "fullscreen" },
    OmidAccessMode: { FULL: "full", DOMAIN: "domain", LIMITED: "limited" },
    UiElements: { AD_ATTRIBUTION: "adAttribution", COUNTDOWN: "countdown" },
    settings: {
      setVpaidMode: noop,
      setVpaidAllowed: noop,
      setLocale: noop,
      setDisableCustomPlaybackForIOS10Plus: noop,
      setAutoPlayAdBreaks: noop,
      setPlayerType: noop,
      setPlayerVersion: noop,
      setNumRedirects: noop,
      setCookiesEnabled: noop,
      setSessionId: noop,
      setFeatureFlags: noop,
      getLocale: function () { return "en"; }
    },
    AdError: AdError,
    AdErrorEvent: AdErrorEvent,
    AdEvent: AdEvent,
    AdsManagerLoadedEvent: AdsManagerLoadedEvent,
    AdDisplayContainer: AdDisplayContainer,
    AdsRenderingSettings: AdsRenderingSettings,
    AdsRequest: AdsRequest,
    AdsManager: AdsManager,
    AdsLoader: AdsLoader,
    ImaSdkSettings: {
      VpaidMode: { DISABLED: 0, ENABLED: 1, INSECURE: 2 }
    }
  };

  window.google.ima = ima;
})();
