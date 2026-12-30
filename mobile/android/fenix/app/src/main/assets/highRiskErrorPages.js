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
}

function injectValues(queryMap) {
  document.title = queryMap.title ?? "";
  document.getElementById("errorTitleText").textContent = queryMap.title ?? "";
  document.getElementById("errorShortDesc").innerHTML =
    queryMap.description ?? "";

  const errorImage = document.getElementById("errorImage");
  if (!queryMap.image || !SAFE_IMAGE_NAME.test(queryMap.image)) {
    errorImage.remove();
  } else {
    errorImage.src = "resource://android/assets/" + queryMap.image;
  }

  if (queryMap.badCertGoBack) {
    document.getElementById("backButton").textContent = queryMap.badCertGoBack;
  }
}

document.addEventListener("DOMContentLoaded", function () {
  if (window.history.length == 1) {
    document.getElementById("backButton").style.display = "none";
  } else {
    document
      .getElementById("backButton")
      .addEventListener("click", () => window.history.back());
  }
});

parseQuery(window.location.search || new URL(document.documentURI).search);
