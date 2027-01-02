/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

/*
 * This web extension looks for known icon tags, collects URLs and available
 * meta data (e.g. sizes) and passes that to the app code.
 */

/**
 * Takes a DOMTokenList and returns a String array.
 */
function sizesToList(sizes) {
  if (sizes == null) {
    return [];
  }

  if (!(sizes instanceof DOMTokenList)) {
    return [];
  }

  return Array.from(sizes);
}

const LINK_ICON_RELS = new Set([
  "icon",
  "shortcut icon",
  "fluid-icon",
  "apple-touch-icon",
  "image_src",
  "apple-touch-icon image_src",
  "apple-touch-icon-precomposed",
]);

const META_ICON_PROPERTIES = new Set([
  "og:image",
  "og:image:url",
  "og:image:secure_url",
]);

const META_ICON_NAMES = new Set([
  "twitter:image",
  "msapplication-tileimage",
]);

let icons = [];

document.querySelectorAll("link[rel]").forEach(function (currentValue) {
  const rawRel = currentValue.getAttribute("rel");
  if (!rawRel) {
    return;
  }
  const normalizedRel = rawRel.trim().replace(/\s+/g, " ").toLowerCase();
  if (LINK_ICON_RELS.has(normalizedRel)) {
    icons.push({
      type: normalizedRel,
      href: currentValue.href,
      sizes: sizesToList(currentValue.sizes),
      mimeType: currentValue.type,
    });
  }
});

document
  .querySelectorAll("meta[property], meta[name]")
  .forEach(function (currentValue) {
    const prop = currentValue.getAttribute("property");
    if (prop) {
      const normalizedProp = prop.trim().toLowerCase();
      if (META_ICON_PROPERTIES.has(normalizedProp)) {
        icons.push({
          type: normalizedProp,
          href: currentValue.content,
        });
      }
    }
    const name = currentValue.getAttribute("name");
    if (name) {
      const normalizedName = name.trim().toLowerCase();
      if (META_ICON_NAMES.has(normalizedName)) {
        icons.push({
          type:
            normalizedName === "msapplication-tileimage"
              ? "msapplication-TileImage"
              : normalizedName,
          href: currentValue.content,
        });
      }
    }
  });

let message = {
  url: document.location.href,
  icons,
};

const sendPromise = browser.runtime.sendNativeMessage(
  "MozacBrowserIcons",
  message
);
if (sendPromise && typeof sendPromise.catch === "function") {
  sendPromise.catch(function () {});
}
