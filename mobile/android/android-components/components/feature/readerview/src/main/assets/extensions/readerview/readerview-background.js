/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at http://mozilla.org/MPL/2.0/. */

// This background script is needed to update the current tab
// and activate reader view.

const cleanupTimers = new Map();
const DOC_TTL_MS = 60000;

function clearCleanupTimer(id) {
  let timer = cleanupTimers.get(id);
  if (timer != null) {
    clearTimeout(timer);
    cleanupTimers.delete(id);
  }
}

browser.runtime.onMessage.addListener(message => {
  switch (message.action) {
    case "addSerializedDoc":
      return (async () => {
        await browser.storage.session.set({ [message.id]: message.doc });
        clearCleanupTimer(message.id);
        let timer = setTimeout(() => {
          cleanupTimers.delete(message.id);
          browser.storage.session.remove(message.id);
        }, DOC_TTL_MS);
        cleanupTimers.set(message.id, timer);
      })();
    case "getSerializedDoc":
      return (async () => {
        clearCleanupTimer(message.id);
        let doc = await browser.storage.session.get(message.id);
        await browser.storage.session.remove(message.id);
        return doc[message.id];
      })();
    default:
      console.error(`Received unsupported action ${message.action}`);
      return false;
  }
});
