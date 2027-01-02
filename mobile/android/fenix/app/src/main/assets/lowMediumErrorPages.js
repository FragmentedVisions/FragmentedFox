/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

/* eslint-disable no-unsanitized/property */ /* bug 1889942 */

const SAFE_IMAGE_NAME = /^[a-zA-Z0-9_-]+\.svg$/;

function parseQuery(queryString) {
  if (queryString[0] === "?") {
    queryString = queryString.slice(1);
  }
  const query = Object.fromEntries(new URLSearchParams(queryString).entries());
  injectValues(query);
  updateShowHSTS(query);
}

function injectValues(queryMap) {
  const tryAgainButton = document.getElementById("errorTryAgain");
  const continueHttpButton = document.getElementById("continueHttp");
  const backFromHttpButton = document.getElementById("backFromHttp");

  document.title = queryMap.title ?? "";
  if (tryAgainButton) {
    tryAgainButton.textContent = queryMap.button ?? "";
  }
  if (continueHttpButton) {
    continueHttpButton.textContent = queryMap.continueHttpButton ?? "";
  }
  if (backFromHttpButton) {
    backFromHttpButton.textContent = queryMap.badCertGoBack ?? "";
  }
  const titleEl = document.getElementById("errorTitleText");
  if (titleEl) {
    titleEl.textContent = queryMap.title ?? "";
  }
  const descEl = document.getElementById("errorShortDesc");
  if (descEl) {
    descEl.innerHTML = queryMap.description ?? "";
  }
  const advancedButton = document.getElementById("advancedButton");
  if (advancedButton) {
    advancedButton.textContent = queryMap.badCertAdvanced ?? "";
  }
  const techInfoEl = document.getElementById("badCertTechnicalInfo");
  if (techInfoEl) {
    techInfoEl.innerHTML = queryMap.badCertTechInfo ?? "";
  }
  const advBackButton = document.getElementById("advancedPanelBackButton");
  if (advBackButton) {
    advBackButton.textContent = queryMap.badCertGoBack ?? "";
  }

  const errorImage = document.getElementById("errorImage");
  if (errorImage) {
    if (!queryMap.image || !SAFE_IMAGE_NAME.test(queryMap.image)) {
      errorImage.remove();
    } else {
      errorImage.src = "resource://android/assets/" + queryMap.image;
    }
  }

  if (queryMap.showContinueHttp === "true") {
    if (tryAgainButton) {
      tryAgainButton.style.display = "none";
    }
  } else {
    if (continueHttpButton) {
      continueHttpButton.style.display = "none";
    }
    if (backFromHttpButton) {
      backFromHttpButton.style.display = "none";
    }
  }

  const errorCodeEl = document.getElementById("errorCode");
  if (errorCodeEl && queryMap.errorCode) {
    errorCodeEl.textContent = queryMap.errorCode;
  }
}

let advancedVisible = false;

function updateShowHSTS(queryMap) {
  const advancedButton = document.getElementById("advancedButton");
  if (!advancedButton) {
    return;
  }
  if (queryMap.showHSTS === "true") {
    advancedButton.style.display = "block";
  } else {
    advancedButton.style.display = "none";
  }
}

function toggleAdvancedAndScroll() {
  const advancedPanel = document.getElementById("badCertAdvancedPanel");
  if (!advancedPanel) {
    return;
  }
  if (advancedVisible) {
    advancedPanel.style.display = "none";
  } else {
    advancedPanel.style.display = "block";
  }
  advancedVisible = !advancedVisible;

  const horizontalLine = document.getElementById("horizontalLine");
  if (advancedPanel.style.display === "block") {
    if (horizontalLine) {
      horizontalLine.hidden = false;
    }
    advancedPanel.scrollIntoView({
      behavior: "smooth",
      block: "center",
      inline: "nearest",
    });
  } else if (horizontalLine) {
    horizontalLine.hidden = true;
  }
}

document.addEventListener("DOMContentLoaded", function () {
  const advBackButton = document.getElementById("advancedPanelBackButton");
  const backFromHttpButton = document.getElementById("backFromHttp");
  if (window.history.length == 1) {
    if (advBackButton) {
      advBackButton.style.display = "none";
    }
    if (backFromHttpButton) {
      backFromHttpButton.style.display = "none";
    }
  } else {
    if (advBackButton) {
      advBackButton.addEventListener("click", () => window.history.back());
    }
    if (backFromHttpButton) {
      backFromHttpButton.addEventListener("click", () => window.history.back());
    }
  }

  const tryAgainButton = document.getElementById("errorTryAgain");
  if (tryAgainButton) {
    tryAgainButton.addEventListener("click", () => window.location.reload());
  }
  const advancedButton = document.getElementById("advancedButton");
  if (advancedButton) {
    advancedButton.addEventListener("click", toggleAdvancedAndScroll);
  }
  const continueHttpButton = document.getElementById("continueHttp");
  if (continueHttpButton) {
    continueHttpButton.addEventListener("click", () => {
      if (typeof document.reloadWithHttpsOnlyException === "function") {
        document.reloadWithHttpsOnlyException();
      }
    });
  }
});

parseQuery(window.location.search || new URL(document.documentURI).search);
