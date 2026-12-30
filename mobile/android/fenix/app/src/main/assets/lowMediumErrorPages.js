/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

/* eslint-disable no-unsanitized/property */ /* bug 1889942 */

const SAFE_IMAGE_NAME = /^[a-zA-Z0-9_-]+\.svg$/;

function parseQuery(queryString) {
  if (queryString[0] === "?") {
    queryString = queryString.substr(1);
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
  tryAgainButton.textContent = queryMap.button ?? "";
  continueHttpButton.textContent = queryMap.continueHttpButton ?? "";
  backFromHttpButton.textContent = queryMap.badCertGoBack ?? "";
  document.getElementById("errorTitleText").textContent = queryMap.title ?? "";
  document.getElementById("errorShortDesc").innerHTML =
    queryMap.description ?? "";
  document.getElementById("advancedButton").textContent =
    queryMap.badCertAdvanced ?? "";
  document.getElementById("badCertTechnicalInfo").innerHTML =
    queryMap.badCertTechInfo ?? "";
  document.getElementById("advancedPanelBackButton").textContent =
    queryMap.badCertGoBack ?? "";

  const errorImage = document.getElementById("errorImage");
  if (!queryMap.image || !SAFE_IMAGE_NAME.test(queryMap.image)) {
    errorImage.remove();
  } else {
    errorImage.src = "resource://android/assets/" + queryMap.image;
  }

  if (queryMap.showContinueHttp === "true") {
    tryAgainButton.style.display = "none";
  } else {
    continueHttpButton.style.display = "none";
    backFromHttpButton.style.display = "none";
  }

  if (queryMap.errorCode) {
    document.getElementById("errorCode").textContent = queryMap.errorCode;
  }
}

let advancedVisible = false;

function updateShowHSTS(queryMap) {
  const advancedButton = document.getElementById("advancedButton");
  if (queryMap.showHSTS === "true") {
    advancedButton.style.display = "block";
  } else {
    advancedButton.style.display = "none";
  }
}

function toggleAdvancedAndScroll() {
  const advancedPanel = document.getElementById("badCertAdvancedPanel");
  if (advancedVisible) {
    advancedPanel.style.display = "none";
  } else {
    advancedPanel.style.display = "block";
  }
  advancedVisible = !advancedVisible;

  const horizontalLine = document.getElementById("horizontalLine");
  if (advancedPanel.style.display === "block") {
    horizontalLine.hidden = false;
    advancedPanel.scrollIntoView({
      behavior: "smooth",
      block: "center",
      inline: "nearest",
    });
  } else {
    horizontalLine.hidden = true;
  }
}

document.addEventListener("DOMContentLoaded", function () {
  if (window.history.length == 1) {
    document.getElementById("advancedPanelBackButton").style.display = "none";
    document.getElementById("backFromHttp").style.display = "none";
  } else {
    document
      .getElementById("advancedPanelBackButton")
      .addEventListener("click", () => window.history.back());
    document
      .getElementById("backFromHttp")
      .addEventListener("click", () => window.history.back());
  }

  document
    .getElementById("errorTryAgain")
    .addEventListener("click", () => window.location.reload());
  document
    .getElementById("advancedButton")
    .addEventListener("click", toggleAdvancedAndScroll);
  document.getElementById("continueHttp").addEventListener("click", () => {
    if (typeof document.reloadWithHttpsOnlyException === "function") {
      document.reloadWithHttpsOnlyException();
    }
  });
});

parseQuery(window.location.search || new URL(document.documentURI).search);
