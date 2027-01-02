(function () {
  "use strict";
  function fbqStub() {}
  fbqStub.callMethod = fbqStub;
  fbqStub.push = fbqStub;
  fbqStub.loaded = true;
  fbqStub.version = "2.0";
  fbqStub.queue = [];
  fbqStub.disablePushState = true;

  if (typeof window.fbq !== "function" || !window.fbq.loaded) {
    window.fbq = fbqStub;
  }
  if (typeof window._fbq !== "function" || !window._fbq.loaded) {
    window._fbq = window.fbq;
  }
})();
