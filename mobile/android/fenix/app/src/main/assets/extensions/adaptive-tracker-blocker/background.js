"use strict";

const PORT_NAME = "fragmentedfoxAdaptiveBlocker";
const PROMOTION_THRESHOLD = 3;
const MAX_NEW_SIGHTINGS_PER_PAGE = 12;
const MAX_SIGHTING_DOMAINS = 1500;
const MAX_TAB_MAP_ENTRIES = 200;
const MAX_RECENT_CLEANED_URLS = 32;
const RECENT_CLEANED_TTL_MS = 5000;
const EVENT_FLUSH_INTERVAL_MS = 250;
const EVENT_BATCH_LIMIT = 50;
const MAX_RECONNECT_DELAY_MS = 5000;

const MULTI_PART_PUBLIC_SUFFIXES = new Set([
  "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "net.uk",
  "com.au", "net.au", "org.au", "edu.au", "gov.au",
  "co.jp", "ne.jp", "or.jp", "ac.jp", "go.jp",
  "co.nz", "net.nz", "org.nz", "govt.nz",
  "co.in", "net.in", "org.in", "gov.in",
  "com.br", "net.br", "org.br", "gov.br",
  "com.mx", "org.mx", "gob.mx",
  "co.za", "org.za", "gov.za",
  "com.cn", "net.cn", "org.cn", "gov.cn",
  "co.kr", "ne.kr", "or.kr",
  "com.tw", "org.tw", "gov.tw",
  "com.sg", "org.sg", "gov.sg",
  "com.hk", "org.hk", "gov.hk",
  "com.ar", "com.tr", "com.pl", "com.es", "com.ru",
  "co.il", "co.id", "co.th",
  "eu.org", "github.io", "gitlab.io", "pages.dev", "vercel.app", "netlify.app",
  "herokuapp.com", "cloudfront.net", "appspot.com", "azurewebsites.net", "blogspot.com"
]);

const EXACT_TRACKING_PARAMS = new Set([
  "fbclid", "gclid", "gbraid", "wbraid", "dclid", "gclsrc", "msclkid", "yclid",
  "mc_cid", "mc_eid", "igshid", "igsh", "s_kwcid", "vero_id", "vero_conv",
  "oly_enc_id", "oly_anon_id", "_hsenc", "_hsmi", "hsctatracking", "mkt_tok",
  "trk_contact", "trk_msg", "trk_module", "trk_sid", "wickedid", "rb_clickid",
  "twclid", "ttclid", "li_fat_id", "sccid", "sclid", "spm", "ref_src", "ref_url",
  "__twitter_impression"
]);

const SI_STRIP_HOSTS = new Set([
  "youtube.com",
  "youtu.be",
  "spotify.com"
]);

const TRACKING_PARAM_PREFIXES = ["utm_", "ga_", "pk_", "mtm_", "hsa_"];

const COOKIELESS_PATH_RE =
  /(?:^|\/)(?:pixel|collect|tr|beacon|telemetry|track|tracker|event|events|metrics|analytics|pageview|imp|impression|1x1\.gif|pixel\.gif)(?:\/|$)/i;

const TRACKING_ID_PARAMS = new Set([
  "uid", "cid", "vid", "tid", "pid", "fbp", "fbc", "ga", "gid",
  "device_id", "session_id", "click_id", "visitor_id", "user_id",
  "client_id", "anon_id", "fingerprint", "fp", "utm_source"
]);

const STRIP_REQUEST_HEADERS_BASE = new Set([
  "cookie",
  "if-none-match",
  "sec-ch-ua",
  "sec-ch-ua-mobile",
  "sec-ch-ua-platform",
  "sec-ch-ua-full-version-list",
  "sec-ch-ua-model",
  "sec-ch-ua-arch",
  "sec-ch-ua-bitness",
  "device-memory",
  "dpr",
  "viewport-width"
]);

const STRIP_QUARANTINE_REQUEST_HEADERS = new Set([
  ...STRIP_REQUEST_HEADERS_BASE,
  "authorization",
  "referer",
  "origin"
]);

const STRIP_RESPONSE_HEADERS = new Set([
  "set-cookie",
  "etag"
]);

const seedBlockedMap = new Map();
const cookieOnlySet = new Set();
const entityMap = new Map();

let config = {
  enabled: true,
  learningEnabled: true,
  strictMode: false,
  stripLinkTrackers: true,
  lockdownNormal: false,
  lockdownPrivate: false,
  salt: ""
};

let learnedRules = new Map();
let userOverrides = new Map();
let siteExceptions = new Set();
let quarantinedNormal = new Set();
let quarantinedPrivate = new Set();
const sightingHashes = new Map();

const tabTopUrl = new Map();
const tabNewSightings = new Map();
const recentCleanedUrls = new Map();
const pendingEvents = [];
const pendingEventKeys = new Set();
let flushTimer = null;

let port = null;
let reconnectDelayMs = 250;
let reconnectTimer = null;
let seedLoaded = false;

function setBoundedMapEntry(map, key, value, maxEntries) {
  if (map.has(key)) {
    map.delete(key);
  } else if (map.size >= maxEntries) {
    const oldestKey = map.keys().next().value;
    if (oldestKey !== undefined) {
      map.delete(oldestKey);
    }
  }
  map.set(key, value);
}

function isLocalOrIpHost(hostname) {
  if (!hostname) {
    return true;
  }
  const h = hostname.toLowerCase();
  if (h === "localhost" || h.endsWith(".localhost") || h.endsWith(".local")) {
    return true;
  }
  if (!h.includes(".")) {
    return true;
  }
  if (h.includes(":")) {
    return true;
  }
  const ipv4 = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(h);
  if (ipv4) {
    return true;
  }
  return false;
}

function getBaseDomain(hostname) {
  if (!hostname) {
    return "";
  }
  const clean = hostname.toLowerCase().replace(/\.$/, "");
  if (isLocalOrIpHost(clean)) {
    return clean;
  }
  const parts = clean.split(".");
  if (parts.length <= 2) {
    return clean;
  }
  const lastTwo = parts.slice(-2).join(".");
  if (MULTI_PART_PUBLIC_SUFFIXES.has(lastTwo) && parts.length >= 3) {
    return parts.slice(-3).join(".");
  }
  return lastTwo;
}

function safeParseUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== "string") {
    return null;
  }
  try {
    const parsed = new URL(rawUrl);
    const p = parsed.protocol;
    if (p !== "http:" && p !== "https:" && p !== "ws:" && p !== "wss:") {
      return null;
    }
    return parsed;
  } catch (_err) {
    return null;
  }
}

function lookupDomainInMap(map, hostname) {
  let cur = hostname;
  while (cur) {
    if (map.has(cur)) {
      return { domain: cur, value: map.get(cur) };
    }
    const idx = cur.indexOf(".");
    if (idx === -1) {
      break;
    }
    cur = cur.slice(idx + 1);
  }
  return null;
}

function isDomainInSet(set, hostname) {
  let cur = hostname;
  while (cur) {
    if (set.has(cur)) {
      return cur;
    }
    const idx = cur.indexOf(".");
    if (idx === -1) {
      break;
    }
    cur = cur.slice(idx + 1);
  }
  return null;
}

function isLockdownActive(isPrivate) {
  return isPrivate ? (config.lockdownPrivate || config.lockdownNormal) : config.lockdownNormal;
}

function isHostQuarantined(hostname, isPrivate) {
  if (!hostname || isLocalOrIpHost(hostname)) {
    return false;
  }
  if (isDomainInSet(quarantinedNormal, hostname) !== null) {
    return true;
  }
  return isPrivate && isDomainInSet(quarantinedPrivate, hostname) !== null;
}

function isTopPageHttps(details) {
  if (details.tabId !== undefined && details.tabId >= 0) {
    const top = tabTopUrl.get(details.tabId);
    if (top) {
      return top.toLowerCase().startsWith("https://");
    }
  }
  const fallback = details.documentUrl || details.originUrl || "";
  return fallback.toLowerCase().startsWith("https://");
}

function isSameEntity(hostA, hostB) {
  const baseA = getBaseDomain(hostA);
  const baseB = getBaseDomain(hostB);
  if (!baseA || !baseB) {
    return true;
  }
  if (baseA === baseB) {
    return true;
  }
  const groupA = entityMap.get(baseA);
  const groupB = entityMap.get(baseB);
  return groupA !== undefined && groupA === groupB;
}

function getFirstPartyHost(details) {
  if (details.tabId !== undefined && details.tabId >= 0) {
    const top = tabTopUrl.get(details.tabId);
    if (top) {
      const topParsed = safeParseUrl(top);
      if (topParsed) {
        return topParsed.hostname.toLowerCase();
      }
    }
  }
  const fallback = details.documentUrl || details.originUrl || "";
  const parsed = safeParseUrl(fallback);
  return parsed ? parsed.hostname.toLowerCase() : "";
}

function isSiteExcepted(firstPartyHost) {
  if (!firstPartyHost) {
    return false;
  }
  const base = getBaseDomain(firstPartyHost);
  return isDomainInSet(siteExceptions, firstPartyHost) !== null ||
    siteExceptions.has(base);
}

function isTrackingParamName(name, baseDomain) {
  const lower = name.toLowerCase();
  if (lower === "si" && SI_STRIP_HOSTS.has(baseDomain)) {
    return true;
  }
  if (EXACT_TRACKING_PARAMS.has(lower)) {
    return true;
  }
  for (let i = 0; i < TRACKING_PARAM_PREFIXES.length; i++) {
    if (lower.startsWith(TRACKING_PARAM_PREFIXES[i])) {
      return true;
    }
  }
  return false;
}

function stripTrackingParams(rawUrl) {
  if (!config.enabled || !config.stripLinkTrackers) {
    return null;
  }
  let parsed;
  try {
    parsed = new URL(rawUrl);
  } catch (_err) {
    return null;
  }
  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    return null;
  }
  const host = parsed.hostname.toLowerCase();
  if (isLocalOrIpHost(host) || isSiteExcepted(host)) {
    return null;
  }
  if (!parsed.search || parsed.search.length <= 1) {
    return null;
  }

  const keys = [];
  for (const key of parsed.searchParams.keys()) {
    keys.push(key.toLowerCase());
  }
  if (keys.includes("oauth_token") || keys.includes("saml") ||
      keys.includes("samlrequest") || keys.includes("samlresponse") ||
      (keys.includes("code") && keys.includes("state"))) {
    return null;
  }

  const baseDomain = getBaseDomain(host);
  let removed = false;
  for (const key of Array.from(parsed.searchParams.keys())) {
    if (isTrackingParamName(key, baseDomain)) {
      parsed.searchParams.delete(key);
      removed = true;
    }
  }
  if (!removed) {
    return null;
  }
  const cleaned = parsed.toString();
  if (cleaned === rawUrl) {
    return null;
  }

  const now = Date.now();
  const lastCleaned = recentCleanedUrls.get(cleaned);
  if (lastCleaned !== undefined && now - lastCleaned < RECENT_CLEANED_TTL_MS) {
    return null;
  }
  setBoundedMapEntry(recentCleanedUrls, cleaned, now, MAX_RECENT_CLEANED_URLS);
  return cleaned;
}

function detectCookielessTrackingCategory(details, reqParsed) {
  if (details.type === "beacon" || details.type === "ping") {
    return "TRACKING_CONTENT";
  }
  if (COOKIELESS_PATH_RE.test(reqParsed.pathname || "")) {
    let paramCount = 0;
    for (const key of reqParsed.searchParams.keys()) {
      paramCount++;
      if (TRACKING_ID_PARAMS.has(key.toLowerCase())) {
        return "TRACKING_CONTENT";
      }
    }
    if (paramCount >= 3 && (
      details.type === "image" ||
      details.type === "script" ||
      details.type === "xmlhttprequest" ||
      details.type === "beacon"
    )) {
      return "TRACKING_CONTENT";
    }
  }
  return null;
}

function hasEtagSupercookieSignal(details) {
  const headers = details.responseHeaders;
  if (!headers) {
    return false;
  }
  if (details.type !== "script" && details.type !== "image" &&
      details.type !== "xmlhttprequest" && details.type !== "sub_frame") {
    return false;
  }
  let etagVal = "";
  let cacheControl = "";
  let contentLength = -1;
  for (let i = 0; i < headers.length; i++) {
    const h = headers[i];
    if (!h || !h.name) {
      continue;
    }
    const name = h.name.toLowerCase();
    const val = (h.value || "").trim();
    if (name === "etag") {
      etagVal = val;
    } else if (name === "cache-control") {
      cacheControl = val.toLowerCase();
    } else if (name === "content-length") {
      const parsedLen = parseInt(val, 10);
      if (!Number.isNaN(parsedLen)) {
        contentLength = parsedLen;
      }
    }
  }
  if (etagVal.length < 16) {
    return false;
  }
  const nonCached = cacheControl.includes("no-store") ||
    cacheControl.includes("private") ||
    cacheControl.includes("max-age=0");
  const tinyPayload = contentLength >= 0 && contentLength <= 256;
  return nonCached || tinyPayload;
}

function decideRequest(reqHost, firstPartyHost, isPrivate = false) {
  if (!config.enabled || !seedLoaded) {
    return { action: "ALLOW" };
  }
  if (!reqHost || !firstPartyHost || isLocalOrIpHost(reqHost)) {
    return { action: "ALLOW" };
  }
  if (isSiteExcepted(firstPartyHost)) {
    return { action: "ALLOW" };
  }
  if (isSameEntity(reqHost, firstPartyHost)) {
    return { action: "ALLOW" };
  }

  const override = lookupDomainInMap(userOverrides, reqHost);
  if (override) {
    const knownCategory =
      lookupDomainInMap(seedBlockedMap, reqHost)?.value ||
      lookupDomainInMap(learnedRules, reqHost)?.value?.category ||
      "TRACKING_CONTENT";
    return {
      action: override.value,
      domain: override.domain,
      category: knownCategory,
      source: "USER"
    };
  }

  const cookieOnlyDomain = isDomainInSet(cookieOnlySet, reqHost) !== null;
  const seedMatch = lookupDomainInMap(seedBlockedMap, reqHost);
  if (seedMatch) {
    const action = cookieOnlyDomain ? "COOKIE_BLOCK" : "BLOCK";
    return {
      action,
      domain: seedMatch.domain,
      category: seedMatch.value,
      source: "SEED"
    };
  }

  const learnedMatch = lookupDomainInMap(learnedRules, reqHost);
  if (learnedMatch) {
    let action = cookieOnlyDomain && learnedMatch.value.action === "BLOCK"
      ? "COOKIE_BLOCK"
      : learnedMatch.value.action;
    let escalatedByLockdown = false;
    if (isLockdownActive(isPrivate) && !cookieOnlyDomain && action === "COOKIE_BLOCK") {
      action = "BLOCK";
      escalatedByLockdown = true;
    }
    return {
      action,
      domain: learnedMatch.domain,
      category: learnedMatch.value.category || "TRACKING_CONTENT",
      source: escalatedByLockdown ? "LOCKDOWN" : "LEARNED"
    };
  }

  return { action: "ALLOW" };
}

function postMessageSafe(msg) {
  if (!port) {
    return false;
  }
  try {
    port.postMessage(msg);
    return true;
  } catch (_err) {
    return false;
  }
}

function queueBlockedEvent(event) {
  const key = `${event.isPrivate ? "P" : "N"}|${event.host}|${event.domain}|${event.action}|${event.cookiesBlocked ? 1 : 0}`;
  if (pendingEventKeys.has(key)) {
    return;
  }
  pendingEventKeys.add(key);
  pendingEvents.push({ key, event });
  if (pendingEvents.length >= EVENT_BATCH_LIMIT) {
    flushBlockedEvents();
  } else if (flushTimer === null) {
    flushTimer = setTimeout(flushBlockedEvents, EVENT_FLUSH_INTERVAL_MS);
  }
}

function flushBlockedEvents() {
  if (flushTimer !== null) {
    clearTimeout(flushTimer);
    flushTimer = null;
  }
  if (pendingEvents.length === 0 || !port) {
    if (pendingEvents.length > EVENT_BATCH_LIMIT * 4) {
      pendingEvents.length = 0;
      pendingEventKeys.clear();
    }
    return;
  }
  const batch = pendingEvents.splice(0, EVENT_BATCH_LIMIT);
  for (let i = 0; i < batch.length; i++) {
    pendingEventKeys.delete(batch[i].key);
  }
  postMessageSafe({ type: "blockedBatch", events: batch.map(item => item.event) });
  if (pendingEvents.length > 0) {
    flushTimer = setTimeout(flushBlockedEvents, EVENT_FLUSH_INTERVAL_MS);
  }
}

async function hashFirstPartyDomain(firstPartyBase) {
  const input = `${config.salt}:${firstPartyBase}`;
  const encoded = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", encoded);
  const bytes = new Uint8Array(digest);
  let hex = "";
  for (let i = 0; i < 12; i++) {
    hex += bytes[i].toString(16).padStart(2, "0");
  }
  return hex;
}

function hasTrackingSignal(details, isResponse) {
  const headers = isResponse ? details.responseHeaders : details.requestHeaders;
  if (!headers) {
    return false;
  }
  const target = isResponse ? "set-cookie" : "cookie";
  for (let i = 0; i < headers.length; i++) {
    if (headers[i].name && headers[i].name.toLowerCase() === target && headers[i].value) {
      return true;
    }
  }
  return false;
}

async function recordTrackingSighting(
  details,
  reqHost,
  firstPartyHost,
  category = "CROSS_SITE_TRACKING_COOKIES"
) {
  if (!config.enabled || !config.learningEnabled || !config.salt || !seedLoaded) {
    return;
  }
  if (details.incognito === true) {
    return;
  }
  if (isLocalOrIpHost(reqHost) || isLocalOrIpHost(firstPartyHost)) {
    return;
  }
  if (isSiteExcepted(firstPartyHost) || isSameEntity(reqHost, firstPartyHost)) {
    return;
  }

  const trackerBase = getBaseDomain(reqHost);
  const firstPartyBase = getBaseDomain(firstPartyHost);
  if (!trackerBase || !firstPartyBase || trackerBase === firstPartyBase) {
    return;
  }
  if (lookupDomainInMap(userOverrides, reqHost) ||
      lookupDomainInMap(seedBlockedMap, reqHost) ||
      lookupDomainInMap(learnedRules, reqHost)) {
    return;
  }

  const tabId = details.tabId;
  if (tabId !== undefined && tabId >= 0) {
    let seenOnPage = tabNewSightings.get(tabId);
    if (!seenOnPage) {
      seenOnPage = new Set();
      setBoundedMapEntry(tabNewSightings, tabId, seenOnPage, MAX_TAB_MAP_ENTRIES);
    }
    if (seenOnPage.has(trackerBase)) {
      return;
    }
    if (seenOnPage.size >= MAX_NEW_SIGHTINGS_PER_PAGE) {
      return;
    }
    seenOnPage.add(trackerBase);
  }

  try {
    const hash = await hashFirstPartyDomain(firstPartyBase);
    if (!config.enabled || !config.learningEnabled) {
      return;
    }
    if (learnedRules.has(trackerBase) || userOverrides.has(trackerBase)) {
      return;
    }
    let hashes = sightingHashes.get(trackerBase);
    if (!hashes) {
      hashes = new Set();
      setBoundedMapEntry(sightingHashes, trackerBase, hashes, MAX_SIGHTING_DOMAINS);
    }
    if (hashes.has(hash)) {
      return;
    }
    hashes.add(hash);

    postMessageSafe({
      type: "sighting",
      domain: trackerBase,
      category,
      hash,
      count: hashes.size
    });

    if (hashes.size >= PROMOTION_THRESHOLD) {
      const inCookieOnly = isDomainInSet(cookieOnlySet, trackerBase) !== null;
      const action = (inCookieOnly || !config.strictMode) ? "COOKIE_BLOCK" : "BLOCK";
      learnedRules.set(trackerBase, { action, category });
      sightingHashes.delete(trackerBase);
      postMessageSafe({
        type: "learned",
        domain: trackerBase,
        category,
        action,
        distinctSites: hashes.size
      });
    }
  } catch (_err) {
    // Keep browsing unaffected if WebCrypto fails.
  }
}

function handleSyncState(msg) {
  config.enabled = msg.enabled !== false;
  config.learningEnabled = msg.learningEnabled !== false;
  config.strictMode = msg.strictMode === true;
  config.stripLinkTrackers = msg.stripLinkTrackers !== false;
  config.lockdownNormal = msg.lockdownNormal === true;
  config.lockdownPrivate = msg.lockdownPrivate === true;
  if (typeof msg.salt === "string") {
    config.salt = msg.salt;
  }

  const nextLearned = new Map();
  if (msg.learnedRules && typeof msg.learnedRules === "object") {
    for (const [domain, rule] of Object.entries(msg.learnedRules)) {
      if (domain && rule && typeof rule.action === "string") {
        nextLearned.set(domain.toLowerCase(), {
          action: rule.action,
          category: rule.category || "TRACKING_CONTENT"
        });
      }
    }
  }
  learnedRules = nextLearned;

  const nextOverrides = new Map();
  if (msg.userOverrides && typeof msg.userOverrides === "object") {
    for (const [domain, action] of Object.entries(msg.userOverrides)) {
      if (domain && typeof action === "string") {
        nextOverrides.set(domain.toLowerCase(), action);
      }
    }
  }
  userOverrides = nextOverrides;

  const nextExceptions = new Set();
  if (Array.isArray(msg.siteExceptions)) {
    for (const host of msg.siteExceptions) {
      if (typeof host === "string" && host.length > 0) {
        nextExceptions.add(host.toLowerCase());
      }
    }
  }
  siteExceptions = nextExceptions;

  const nextQuarantinedNormal = new Set();
  if (Array.isArray(msg.quarantinedNormal)) {
    for (const host of msg.quarantinedNormal) {
      if (typeof host === "string" && host.length > 0) {
        nextQuarantinedNormal.add(host.toLowerCase());
      }
    }
  }
  quarantinedNormal = nextQuarantinedNormal;

  const nextQuarantinedPrivate = new Set();
  if (Array.isArray(msg.quarantinedPrivate)) {
    for (const host of msg.quarantinedPrivate) {
      if (typeof host === "string" && host.length > 0) {
        nextQuarantinedPrivate.add(host.toLowerCase());
      }
    }
  }
  quarantinedPrivate = nextQuarantinedPrivate;

  if (msg.resetSightings === true) {
    sightingHashes.clear();
  } else if (msg.sightings && typeof msg.sightings === "object") {
    sightingHashes.clear();
    for (const [domain, list] of Object.entries(msg.sightings)) {
      if (domain && Array.isArray(list)) {
        setBoundedMapEntry(
          sightingHashes,
          domain.toLowerCase(),
          new Set(list),
          MAX_SIGHTING_DOMAINS
        );
      }
    }
  }
}

function connectNativePort() {
  if (reconnectTimer !== null) {
    clearTimeout(reconnectTimer);
    reconnectTimer = null;
  }
  try {
    const nextPort = browser.runtime.connectNative(PORT_NAME);
    port = nextPort;
    reconnectDelayMs = 250;

    nextPort.onMessage.addListener(msg => {
      if (msg && msg.type === "syncState") {
        handleSyncState(msg);
      }
    });

    nextPort.onDisconnect.addListener(() => {
      if (port === nextPort) {
        port = null;
      }
      scheduleReconnect();
    });

    if (pendingEvents.length > 0) {
      flushBlockedEvents();
    }
  } catch (_err) {
    port = null;
    scheduleReconnect();
  }
}

function scheduleReconnect() {
  if (reconnectTimer !== null) {
    return;
  }
  const delay = reconnectDelayMs;
  reconnectDelayMs = Math.min(reconnectDelayMs * 2, MAX_RECONNECT_DELAY_MS);
  reconnectTimer = setTimeout(() => {
    reconnectTimer = null;
    connectNativePort();
  }, delay);
}

async function loadSeedList() {
  try {
    const res = await fetch(browser.runtime.getURL("seed-trackers.json"));
    const data = await res.json();
    if (data.blocked && typeof data.blocked === "object") {
      for (const [domain, category] of Object.entries(data.blocked)) {
        seedBlockedMap.set(domain.toLowerCase(), category);
      }
    }
    if (Array.isArray(data.cookieOnly)) {
      for (const domain of data.cookieOnly) {
        cookieOnlySet.add(domain.toLowerCase());
      }
    }
    if (Array.isArray(data.entityGroups)) {
      data.entityGroups.forEach((group, idx) => {
        if (Array.isArray(group)) {
          for (const domain of group) {
            entityMap.set(getBaseDomain(domain), idx);
          }
        }
      });
    }
    seedLoaded = true;
  } catch (_err) {
    seedLoaded = true;
  }
}

if (browser.tabs && browser.tabs.onRemoved) {
  browser.tabs.onRemoved.addListener(tabId => {
    tabTopUrl.delete(tabId);
    tabNewSightings.delete(tabId);
  });
}

browser.webRequest.onBeforeRequest.addListener(
  details => {
    const reqParsed = safeParseUrl(details.url);
    if (!reqParsed) {
      return {};
    }
    const reqHost = reqParsed.hostname.toLowerCase();
    const isPrivate = details.incognito === true;

    if (details.type === "main_frame") {
      const cleanedUrl = stripTrackingParams(details.url);
      if (cleanedUrl) {
        postMessageSafe({
          type: "linkCleaned",
          isPrivate
        });
        return { redirectUrl: cleanedUrl };
      }
      if (details.tabId !== undefined && details.tabId >= 0) {
        setBoundedMapEntry(tabTopUrl, details.tabId, details.url, MAX_TAB_MAP_ENTRIES);
        tabNewSightings.delete(details.tabId);
      }
      postMessageSafe({
        type: "pageNavigation",
        host: reqHost,
        isPrivate
      });
      return {};
    }

    const firstPartyHost = getFirstPartyHost(details);

    if (config.enabled && isHostQuarantined(reqHost, isPrivate)) {
      queueBlockedEvent({
        host: firstPartyHost || reqHost,
        url: details.url,
        domain: getBaseDomain(reqHost) || reqHost,
        category: "TRACKING_CONTENT",
        action: "BLOCK",
        source: "QUARANTINE",
        cookiesBlocked: false,
        isPrivate
      });
      return { cancel: true };
    }

    if (config.enabled && !isLocalOrIpHost(reqHost) && (reqParsed.username || reqParsed.password)) {
      return { cancel: true };
    }

    if (config.enabled && isLockdownActive(isPrivate) &&
        !isLocalOrIpHost(reqHost) &&
        !isSiteExcepted(firstPartyHost) &&
        !isSameEntity(reqHost, firstPartyHost)) {
      if ((reqParsed.protocol === "http:" || reqParsed.protocol === "ws:") && isTopPageHttps(details)) {
        queueBlockedEvent({
          host: firstPartyHost || reqHost,
          url: details.url,
          domain: getBaseDomain(reqHost) || reqHost,
          category: "TRACKING_CONTENT",
          action: "BLOCK",
          source: "LOCKDOWN",
          cookiesBlocked: false,
          isPrivate
        });
        return { cancel: true };
      }
      if ((details.type === "beacon" || details.type === "ping" || details.type === "websocket") &&
          isDomainInSet(cookieOnlySet, reqHost) === null &&
          !lookupDomainInMap(userOverrides, reqHost)) {
        queueBlockedEvent({
          host: firstPartyHost || reqHost,
          url: details.url,
          domain: getBaseDomain(reqHost) || reqHost,
          category: "TRACKING_CONTENT",
          action: "BLOCK",
          source: "LOCKDOWN",
          cookiesBlocked: false,
          isPrivate
        });
        return { cancel: true };
      }
    }

    const decision = decideRequest(reqHost, firstPartyHost, isPrivate);
    if (decision.action === "BLOCK") {
      queueBlockedEvent({
        host: firstPartyHost,
        url: details.url,
        domain: decision.domain,
        category: decision.category,
        action: "BLOCK",
        source: decision.source,
        cookiesBlocked: false,
        isPrivate
      });
      return { cancel: true };
    }

    if (decision.action === "ALLOW") {
      const cookielessCategory = detectCookielessTrackingCategory(details, reqParsed);
      if (cookielessCategory) {
        recordTrackingSighting(details, reqHost, firstPartyHost, cookielessCategory);
      }
    }

    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);

browser.webRequest.onBeforeSendHeaders.addListener(
  details => {
    if (details.type === "main_frame") {
      return {};
    }
    const reqParsed = safeParseUrl(details.url);
    if (!reqParsed) {
      return {};
    }
    const reqHost = reqParsed.hostname.toLowerCase();
    const firstPartyHost = getFirstPartyHost(details);
    const isPrivate = details.incognito === true;

    if (config.enabled && isHostQuarantined(reqHost, isPrivate)) {
      const headers = details.requestHeaders || [];
      const filtered = headers.filter(
        h => !h.name || !STRIP_QUARANTINE_REQUEST_HEADERS.has(h.name.toLowerCase())
      );
      if (filtered.length !== headers.length) {
        return { requestHeaders: filtered };
      }
      return {};
    }

    const decision = decideRequest(reqHost, firstPartyHost, isPrivate);

    if (decision.action === "COOKIE_BLOCK") {
      const stripReferer = isDomainInSet(cookieOnlySet, reqHost) === null;
      const headers = details.requestHeaders || [];
      const filtered = headers.filter(h => {
        if (!h.name) {
          return true;
        }
        const lower = h.name.toLowerCase();
        if (lower === "referer") {
          return !stripReferer;
        }
        return !STRIP_REQUEST_HEADERS_BASE.has(lower);
      });
      if (filtered.length !== headers.length) {
        queueBlockedEvent({
          host: firstPartyHost,
          url: details.url,
          domain: decision.domain,
          category: decision.category,
          action: "COOKIE_BLOCK",
          source: decision.source,
          cookiesBlocked: true,
          isPrivate
        });
        return { requestHeaders: filtered };
      }
      return {};
    }

    if (config.enabled &&
        decision.action === "ALLOW" &&
        isLockdownActive(isPrivate) &&
        !isLocalOrIpHost(reqHost) &&
        !isSiteExcepted(firstPartyHost) &&
        !isSameEntity(reqHost, firstPartyHost) &&
        !lookupDomainInMap(userOverrides, reqHost)) {
      const stripReferer = isDomainInSet(cookieOnlySet, reqHost) === null;
      const headers = details.requestHeaders || [];
      const filtered = headers.filter(h => {
        if (!h.name) {
          return true;
        }
        const lower = h.name.toLowerCase();
        if (lower === "referer") {
          return !stripReferer;
        }
        return !STRIP_REQUEST_HEADERS_BASE.has(lower);
      });
      if (filtered.length !== headers.length) {
        queueBlockedEvent({
          host: firstPartyHost || reqHost,
          url: details.url,
          domain: getBaseDomain(reqHost) || reqHost,
          category: "CROSS_SITE_TRACKING_COOKIES",
          action: "COOKIE_BLOCK",
          source: "LOCKDOWN",
          cookiesBlocked: true,
          isPrivate
        });
        return { requestHeaders: filtered };
      }
      return {};
    }

    if (decision.action === "ALLOW" && hasTrackingSignal(details, false)) {
      recordTrackingSighting(details, reqHost, firstPartyHost, "CROSS_SITE_TRACKING_COOKIES");
    }

    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking", "requestHeaders"]
);

browser.webRequest.onHeadersReceived.addListener(
  details => {
    if (details.type === "main_frame") {
      return {};
    }
    const reqParsed = safeParseUrl(details.url);
    if (!reqParsed) {
      return {};
    }
    const reqHost = reqParsed.hostname.toLowerCase();
    const firstPartyHost = getFirstPartyHost(details);
    const isPrivate = details.incognito === true;

    if (config.enabled && isHostQuarantined(reqHost, isPrivate)) {
      const headers = details.responseHeaders || [];
      const filtered = headers.filter(h => !h.name || !STRIP_RESPONSE_HEADERS.has(h.name.toLowerCase()));
      if (filtered.length !== headers.length) {
        return { responseHeaders: filtered };
      }
      return {};
    }

    const decision = decideRequest(reqHost, firstPartyHost, isPrivate);

    if (decision.action === "COOKIE_BLOCK") {
      const headers = details.responseHeaders || [];
      const filtered = headers.filter(h => !h.name || !STRIP_RESPONSE_HEADERS.has(h.name.toLowerCase()));
      if (filtered.length !== headers.length) {
        queueBlockedEvent({
          host: firstPartyHost,
          url: details.url,
          domain: decision.domain,
          category: decision.category,
          action: "COOKIE_BLOCK",
          source: decision.source,
          cookiesBlocked: true,
          isPrivate
        });
        return { responseHeaders: filtered };
      }
      return {};
    }

    if (config.enabled &&
        decision.action === "ALLOW" &&
        isLockdownActive(isPrivate) &&
        !isLocalOrIpHost(reqHost) &&
        !isSiteExcepted(firstPartyHost) &&
        !isSameEntity(reqHost, firstPartyHost) &&
        !lookupDomainInMap(userOverrides, reqHost)) {
      const headers = details.responseHeaders || [];
      const filtered = headers.filter(h => !h.name || !STRIP_RESPONSE_HEADERS.has(h.name.toLowerCase()));
      if (filtered.length !== headers.length) {
        queueBlockedEvent({
          host: firstPartyHost || reqHost,
          url: details.url,
          domain: getBaseDomain(reqHost) || reqHost,
          category: "CROSS_SITE_TRACKING_COOKIES",
          action: "COOKIE_BLOCK",
          source: "LOCKDOWN",
          cookiesBlocked: true,
          isPrivate
        });
        return { responseHeaders: filtered };
      }
      return {};
    }

    if (decision.action === "ALLOW" &&
        (hasTrackingSignal(details, true) || hasEtagSupercookieSignal(details))) {
      recordTrackingSighting(details, reqHost, firstPartyHost, "CROSS_SITE_TRACKING_COOKIES");
    }

    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking", "responseHeaders"]
);

loadSeedList();
connectNativePort();
