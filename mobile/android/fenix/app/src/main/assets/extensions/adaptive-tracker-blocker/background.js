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

const MAX_CNAME_CACHE = 500;
const CNAME_TTL_MS = 10 * 60 * 1000;
const CNAME_NEGATIVE_TTL_MS = 60 * 1000;
const CNAME_RESOLVE_TIMEOUT_MS = 150;

const FIRST_PARTY_TRACKING_COOKIES = new Set([
  "_fbp", "_fbc", "_ga", "_gid", "_gat",
  "_gcl_au", "_gcl_aw", "_gcl_dc",
  "_uetvid", "_uetsid", "_ttp", "_tt_enable_cookie",
  "_pin_unauth", "_scid", "_rdt_uuid",
  "hubspotutk", "__hstc", "__hssc",
  "_clck", "_clsk", "_hjid", "ajs_anonymous_id"
]);

const FIRST_PARTY_TRACKING_COOKIE_PREFIXES = ["_ga_", "_gat_", "_hjsessionuser_"];

const CLICK_REDIRECT_RULES = [
  { hosts: ["l.facebook.com", "lm.facebook.com", "m.facebook.com"], pathPrefix: "/l.php", params: ["u"] },
  { hosts: ["l.instagram.com"], pathPrefix: "/", params: ["u"] },
  { hosts: ["out.reddit.com"], pathPrefix: "/", params: ["url"] },
  { hosts: ["www.google.com", "google.com"], pathPrefix: "/url", params: ["q", "url"] },
  { hosts: ["www.youtube.com", "youtube.com"], pathPrefix: "/redirect", params: ["q"] },
  { hosts: ["clicks.trx-hub.com"], pathPrefix: "/", params: ["q"] },
  { hosts: ["go.skimresources.com", "go.redirectingat.com"], pathPrefix: "/", params: ["url"] },
  { hosts: ["click.linksynergy.com"], pathPrefix: "/", params: ["murl"] },
  {
    hosts: ["www.anrdoezrs.net", "www.dpbolvw.net", "www.jdoqocy.com", "www.kqzyfj.com", "www.tkqlhce.com"],
    pathPrefix: "/",
    params: ["url"]
  },
  { hosts: ["t.umblr.com"], pathPrefix: "/redirect", params: ["z"] },
  { hosts: ["slack-redir.net"], pathPrefix: "/link", params: ["url"] },
  { hosts: ["gate.sc"], pathPrefix: "/", params: ["url"] },
  { hosts: ["vk.com"], pathPrefix: "/away.php", params: ["to"] },
  { hosts: ["steamcommunity.com"], pathPrefix: "/linkfilter", params: ["u", "url"] },
  { hosts: ["disq.us"], pathPrefix: "/url", params: ["url"] },
  { hosts: [], hostSuffixes: ["safelinks.protection.outlook.com"], pathPrefix: "/", params: ["url"] }
];

const NOOP_SURROGATE_HOSTS = new Set([
  "cdn.optimizely.com",
  "cdn.segment.com",
  "bat.bing.com",
  "static.hotjar.com",
  "js.hs-scripts.com",
  "snap.licdn.com",
  "static.chartbeat.com",
  "sb.scorecardresearch.com",
  "static.criteo.net",
  "cdn.taboola.com",
  "widgets.outbrain.com",
  "cdn.confiant-integrations.net",
  "js-sec.indexww.com"
]);

const seedBlockedMap = new Map();
const cookieOnlySet = new Set();
const entityMap = new Map();

let config = {
  enabled: true,
  learningEnabled: true,
  strictMode: false,
  stripLinkTrackers: true,
  cnameUncloaking: true,
  useSurrogates: true,
  stripFirstPartyTrackingCookies: true,
  blockThirdPartyBeacons: true,
  stripCrossSiteReferrers: false,
  webrtcStrictProtection: true,
  lockdownNormal: false,
  lockdownPrivate: false,
  salt: ""
};

let learnedRules = new Map();
let userOverrides = new Map();
let siteOverrides = new Map();
let siteExceptions = new Set();
let privateSiteExceptions = new Set();
let compatibilitySites = new Set();
let quarantinedNormal = new Set();
let quarantinedPrivate = new Set();
const sightingHashes = new Map();
const cnameCache = new Map();
const privateCnameCache = new Map();
const inFlightCnameResolves = new Map();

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

function isSiteExcepted(firstPartyHost, isPrivate = false) {
  if (!firstPartyHost) {
    return false;
  }
  const base = getBaseDomain(firstPartyHost);
  if (isDomainInSet(siteExceptions, firstPartyHost) !== null || siteExceptions.has(base)) {
    return true;
  }
  if (isPrivate) {
    return isDomainInSet(privateSiteExceptions, firstPartyHost) !== null ||
      privateSiteExceptions.has(base);
  }
  return false;
}

function isCompatibilitySite(firstPartyHost) {
  if (!firstPartyHost) {
    return false;
  }
  const base = getBaseDomain(firstPartyHost);
  return isDomainInSet(compatibilitySites, firstPartyHost) !== null ||
    compatibilitySites.has(base);
}

function lookupSiteOverride(firstPartyHost, reqHost) {
  if (!firstPartyHost || !reqHost) {
    return null;
  }
  const exactMap = siteOverrides.get(firstPartyHost);
  if (exactMap) {
    const match = lookupDomainInMap(exactMap, reqHost);
    if (match) {
      return match;
    }
  }
  const base = getBaseDomain(firstPartyHost);
  if (base && base !== firstPartyHost) {
    const baseMap = siteOverrides.get(base);
    if (baseMap) {
      const match = lookupDomainInMap(baseMap, reqHost);
      if (match) {
        return match;
      }
    }
  }
  return null;
}

function isFirstPartyTrackingCookieName(name) {
  if (!name) {
    return false;
  }
  const lower = name.trim().toLowerCase();
  if (FIRST_PARTY_TRACKING_COOKIES.has(lower)) {
    return true;
  }
  for (let i = 0; i < FIRST_PARTY_TRACKING_COOKIE_PREFIXES.length; i++) {
    if (lower.startsWith(FIRST_PARTY_TRACKING_COOKIE_PREFIXES[i])) {
      return true;
    }
  }
  return false;
}

function extractCookieNameFromHeader(headerValue) {
  if (!headerValue) {
    return "";
  }
  const eqIndex = headerValue.indexOf("=");
  const semiIndex = headerValue.indexOf(";");
  const end = eqIndex >= 0 && (semiIndex < 0 || eqIndex < semiIndex) ? eqIndex : semiIndex;
  return (end >= 0 ? headerValue.slice(0, end) : headerValue).trim();
}

function getSurrogatePath(reqHost, pathname) {
  const host = (reqHost || "").toLowerCase();
  const path = (pathname || "").toLowerCase();
  if ((host === "www.googletagmanager.com" || host === "googletagmanager.com") &&
      (path.startsWith("/gtag/js") || path.startsWith("/gtm.js"))) {
    return "surrogates/gtag.js";
  }
  if ((host === "www.google-analytics.com" || host === "google-analytics.com") &&
      (path.startsWith("/analytics.js") || path.startsWith("/ga.js"))) {
    return "surrogates/gtag.js";
  }
  if (host === "connect.facebook.net" && path.includes("fbevents.js")) {
    return "surrogates/fbevents.js";
  }
  if ((host === "securepubads.g.doubleclick.net" || host === "www.googletagservices.com" ||
       host === "googletagservices.com") && path.includes("gpt.js")) {
    return "surrogates/gpt.js";
  }
  if (host === "imasdk.googleapis.com" && path.includes("ima3")) {
    return "surrogates/ima.js";
  }
  if (host === "c.amazon-adsystem.com" && path.includes("apstag.js")) {
    return "surrogates/apstag.js";
  }
  if (NOOP_SURROGATE_HOSTS.has(host)) {
    return "surrogates/noop.js";
  }
  return null;
}

function unwrapClickRedirect(rawUrl, isPrivate = false) {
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
  const path = (parsed.pathname || "/").toLowerCase();
  for (let i = 0; i < CLICK_REDIRECT_RULES.length; i++) {
    const rule = CLICK_REDIRECT_RULES[i];
    const exactMatch = rule.hosts.includes(host);
    const suffixMatch = Array.isArray(rule.hostSuffixes) &&
      rule.hostSuffixes.some(suffix => host === suffix || host.endsWith("." + suffix));
    if (!exactMatch && !suffixMatch) {
      continue;
    }
    if (!path.startsWith(rule.pathPrefix)) {
      continue;
    }
    for (let j = 0; j < rule.params.length; j++) {
      const candidate = parsed.searchParams.get(rule.params[j]);
      if (!candidate) {
        continue;
      }
      let target;
      try {
        target = new URL(candidate);
      } catch (_err) {
        continue;
      }
      if (target.protocol !== "http:" && target.protocol !== "https:") {
        continue;
      }
      if (target.username || target.password) {
        continue;
      }
      const targetHost = target.hostname.toLowerCase();
      if (!targetHost || isLocalOrIpHost(targetHost) || targetHost === host) {
        continue;
      }
      const rawTarget = target.toString();
      const finalUrl = stripTrackingParams(rawTarget, false, isPrivate) || rawTarget;
      const now = Date.now();
      const lastCleaned = recentCleanedUrls.get(finalUrl);
      if (lastCleaned !== undefined && now - lastCleaned < RECENT_CLEANED_TTL_MS) {
        return null;
      }
      setBoundedMapEntry(recentCleanedUrls, finalUrl, now, MAX_RECENT_CLEANED_URLS);
      return finalUrl;
    }
  }
  return null;
}

function getCnameCacheEntry(host, isPrivate) {
  const cache = isPrivate ? privateCnameCache : cnameCache;
  const entry = cache.get(host);
  if (!entry) {
    return undefined;
  }
  const ttl = entry.ttlMs || CNAME_TTL_MS;
  if (Date.now() - entry.ts > ttl) {
    cache.delete(host);
    return undefined;
  }
  return entry;
}

function evaluateCnameTarget(canonicalName, reqHost, firstPartyHost, isPrivate) {
  if (!canonicalName) {
    return null;
  }
  const cleanCname = canonicalName.trim().toLowerCase().replace(/\.$/, "");
  if (!cleanCname || cleanCname === reqHost || isLocalOrIpHost(cleanCname)) {
    return null;
  }
  if (getBaseDomain(cleanCname) === getBaseDomain(firstPartyHost) ||
      isSameEntity(cleanCname, firstPartyHost)) {
    return null;
  }
  const cookieOnlyDomain = isDomainInSet(cookieOnlySet, cleanCname) !== null;
  const seedMatch = lookupDomainInMap(seedBlockedMap, cleanCname);
  if (seedMatch) {
    return {
      action: cookieOnlyDomain ? "COOKIE_BLOCK" : "BLOCK",
      domain: reqHost,
      category: seedMatch.value,
      source: "CNAME",
      cnameTarget: cleanCname
    };
  }
  const learnedMatch = lookupDomainInMap(learnedRules, cleanCname);
  if (learnedMatch) {
    let action = cookieOnlyDomain && learnedMatch.value.action === "BLOCK"
      ? "COOKIE_BLOCK"
      : learnedMatch.value.action;
    if (isLockdownActive(isPrivate) && !cookieOnlyDomain && action === "COOKIE_BLOCK") {
      action = "BLOCK";
    }
    return {
      action,
      domain: reqHost,
      category: learnedMatch.value.category || "TRACKING_CONTENT",
      source: "CNAME",
      cnameTarget: cleanCname
    };
  }
  return null;
}

function shouldCheckCnameCloak(details, reqHost, firstPartyHost) {
  if (!config.enabled || !config.cnameUncloaking || !seedLoaded) {
    return false;
  }
  if (details.type === "main_frame" || !reqHost || !firstPartyHost) {
    return false;
  }
  if (reqHost === firstPartyHost || isLocalOrIpHost(reqHost)) {
    return false;
  }
  if (getBaseDomain(reqHost) !== getBaseDomain(firstPartyHost)) {
    return false;
  }
  const isPrivate = details.incognito === true;
  if (isSiteExcepted(firstPartyHost, isPrivate) || isCompatibilitySite(firstPartyHost)) {
    return false;
  }
  if (lookupSiteOverride(firstPartyHost, reqHost) || lookupDomainInMap(userOverrides, reqHost)) {
    return false;
  }
  return true;
}

function resolveCnameAsync(reqHost, isPrivate) {
  if (!browser.dns || typeof browser.dns.resolve !== "function") {
    return Promise.resolve(null);
  }
  const cache = isPrivate ? privateCnameCache : cnameCache;
  const inflightKey = (isPrivate ? "p:" : "n:") + reqHost;
  let resolvePromise = inFlightCnameResolves.get(inflightKey);
  if (!resolvePromise) {
    resolvePromise = browser.dns.resolve(reqHost, ["canonical_name"])
      .then(record => {
        const canonical = record && typeof record.canonicalName === "string"
          ? record.canonicalName.trim().toLowerCase().replace(/\.$/, "")
          : null;
        return canonical || null;
      })
      .catch(() => null)
      .then(canonical => {
        setBoundedMapEntry(
          cache,
          reqHost,
          { canonicalName: canonical, ts: Date.now(), ttlMs: canonical ? CNAME_TTL_MS : CNAME_NEGATIVE_TTL_MS },
          MAX_CNAME_CACHE
        );
        inFlightCnameResolves.delete(inflightKey);
        return canonical;
      });
    inFlightCnameResolves.set(inflightKey, resolvePromise);
  }

  let timerId = null;
  let timedOut = false;
  const timeoutPromise = new Promise(resolve => {
    timerId = setTimeout(() => {
      timedOut = true;
      resolve(null);
    }, CNAME_RESOLVE_TIMEOUT_MS);
  });

  return Promise.race([resolvePromise, timeoutPromise]).then(canonical => {
    if (timerId !== null) {
      clearTimeout(timerId);
    }
    if (timedOut) {
      const existing = cache.get(reqHost);
      if (!existing || !existing.canonicalName) {
        setBoundedMapEntry(
          cache,
          reqHost,
          { canonicalName: null, ts: Date.now(), ttlMs: CNAME_NEGATIVE_TTL_MS },
          MAX_CNAME_CACHE
        );
      }
    }
    return canonical;
  });
}

function applyWebRtcPolicy() {
  if (!browser.privacy || !browser.privacy.network || !browser.privacy.network.webRTCIPHandlingPolicy) {
    return;
  }
  try {
    if (config.enabled && config.webrtcStrictProtection) {
      browser.privacy.network.webRTCIPHandlingPolicy
        .set({ value: "disable_non_proxied_udp" })
        .catch(() => {});
    } else {
      browser.privacy.network.webRTCIPHandlingPolicy
        .clear({})
        .catch(() => {});
    }
  } catch (_err) {
    // Keep browsing unaffected if privacy API is unavailable.
  }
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

function stripTrackingParams(rawUrl, record = true, isPrivate = false) {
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
  if (isLocalOrIpHost(host) || isSiteExcepted(host, isPrivate)) {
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

  if (record) {
    const now = Date.now();
    const lastCleaned = recentCleanedUrls.get(cleaned);
    if (lastCleaned !== undefined && now - lastCleaned < RECENT_CLEANED_TTL_MS) {
      return null;
    }
    setBoundedMapEntry(recentCleanedUrls, cleaned, now, MAX_RECENT_CLEANED_URLS);
  }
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
  if (isSiteExcepted(firstPartyHost, isPrivate)) {
    return { action: "ALLOW" };
  }
  if (isSameEntity(reqHost, firstPartyHost)) {
    return { action: "ALLOW" };
  }

  const siteOverride = lookupSiteOverride(firstPartyHost, reqHost);
  if (siteOverride) {
    const knownCategory =
      lookupDomainInMap(seedBlockedMap, reqHost)?.value ||
      lookupDomainInMap(learnedRules, reqHost)?.value?.category ||
      "TRACKING_CONTENT";
    return {
      action: siteOverride.value,
      domain: siteOverride.domain,
      category: knownCategory,
      source: "SITE_USER"
    };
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

  const compatMode = isCompatibilitySite(firstPartyHost);
  const cookieOnlyMatch = isDomainInSet(cookieOnlySet, reqHost);
  const cookieOnlyDomain = cookieOnlyMatch !== null;
  const seedMatch = lookupDomainInMap(seedBlockedMap, reqHost);
  if (seedMatch) {
    const cookieOnlyOverridesSeed =
      cookieOnlyMatch !== null && cookieOnlyMatch.length >= seedMatch.domain.length;
    const action = (cookieOnlyOverridesSeed || compatMode) ? "COOKIE_BLOCK" : "BLOCK";
    return {
      action,
      domain: seedMatch.domain,
      category: seedMatch.value,
      source: "SEED"
    };
  }

  const learnedMatch = lookupDomainInMap(learnedRules, reqHost);
  if (learnedMatch) {
    let action = (cookieOnlyDomain || compatMode) && learnedMatch.value.action === "BLOCK"
      ? "COOKIE_BLOCK"
      : learnedMatch.value.action;
    let escalatedByLockdown = false;
    if (!compatMode && isLockdownActive(isPrivate) && !cookieOnlyDomain && action === "COOKIE_BLOCK") {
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
  if (isSiteExcepted(firstPartyHost, details.incognito === true) || isSameEntity(reqHost, firstPartyHost)) {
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
  config.cnameUncloaking = msg.cnameUncloaking !== false;
  config.useSurrogates = msg.useSurrogates !== false;
  config.stripFirstPartyTrackingCookies = msg.stripFirstPartyTrackingCookies !== false;
  config.blockThirdPartyBeacons = msg.blockThirdPartyBeacons !== false;
  config.stripCrossSiteReferrers = msg.stripCrossSiteReferrers === true;
  config.webrtcStrictProtection = msg.webrtcStrictProtection !== false;
  config.lockdownNormal = msg.lockdownNormal === true;
  config.lockdownPrivate = msg.lockdownPrivate === true;
  if (typeof msg.salt === "string") {
    config.salt = msg.salt;
  }

  if (msg.clearPrivate === true) {
    privateCnameCache.clear();
    privateSiteExceptions.clear();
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

  const nextSiteOverrides = new Map();
  if (msg.siteOverrides && typeof msg.siteOverrides === "object") {
    for (const [siteHost, mapObj] of Object.entries(msg.siteOverrides)) {
      if (!siteHost || !mapObj || typeof mapObj !== "object") {
        continue;
      }
      const domainMap = new Map();
      for (const [domain, action] of Object.entries(mapObj)) {
        if (domain && typeof action === "string") {
          domainMap.set(domain.toLowerCase(), action);
        }
      }
      if (domainMap.size > 0) {
        nextSiteOverrides.set(siteHost.toLowerCase(), domainMap);
      }
    }
  }
  siteOverrides = nextSiteOverrides;

  const nextExceptions = new Set();
  if (Array.isArray(msg.siteExceptions)) {
    for (const host of msg.siteExceptions) {
      if (typeof host === "string" && host.length > 0) {
        nextExceptions.add(host.toLowerCase());
      }
    }
  }
  siteExceptions = nextExceptions;

  const nextPrivateExceptions = new Set();
  if (Array.isArray(msg.privateSiteExceptions)) {
    for (const host of msg.privateSiteExceptions) {
      if (typeof host === "string" && host.length > 0) {
        nextPrivateExceptions.add(host.toLowerCase());
      }
    }
  }
  privateSiteExceptions = nextPrivateExceptions;

  const nextCompatSites = new Set();
  if (Array.isArray(msg.compatibilitySites)) {
    for (const host of msg.compatibilitySites) {
      if (typeof host === "string" && host.length > 0) {
        nextCompatSites.add(host.toLowerCase());
      }
    }
  }
  compatibilitySites = nextCompatSites;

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

  applyWebRtcPolicy();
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
    if (reqParsed.protocol !== "http:" &&
        reqParsed.protocol !== "https:" &&
        reqParsed.protocol !== "ws:" &&
        reqParsed.protocol !== "wss:") {
      return {};
    }
    const reqHost = reqParsed.hostname.toLowerCase();
    const isPrivate = details.incognito === true;

    if (details.type === "main_frame") {
      const unwrappedUrl = unwrapClickRedirect(details.url, isPrivate);
      if (unwrappedUrl) {
        const targetParsed = safeParseUrl(unwrappedUrl);
        postMessageSafe({
          type: "linkCleaned",
          host: targetParsed ? targetParsed.hostname.toLowerCase() : reqHost,
          kind: "redirect",
          isPrivate
        });
        return { redirectUrl: unwrappedUrl };
      }
      const cleanedUrl = stripTrackingParams(details.url, true, isPrivate);
      if (cleanedUrl) {
        const cleanedParsed = safeParseUrl(cleanedUrl);
        postMessageSafe({
          type: "linkCleaned",
          host: cleanedParsed ? cleanedParsed.hostname.toLowerCase() : reqHost,
          kind: "params",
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

    if (config.enabled &&
        config.blockThirdPartyBeacons &&
        (details.type === "beacon" || details.type === "ping") &&
        !isLocalOrIpHost(reqHost) &&
        !isSiteExcepted(firstPartyHost, isPrivate) &&
        !isCompatibilitySite(firstPartyHost) &&
        !isSameEntity(reqHost, firstPartyHost) &&
        isDomainInSet(cookieOnlySet, reqHost) === null &&
        !lookupSiteOverride(firstPartyHost, reqHost) &&
        !lookupDomainInMap(userOverrides, reqHost)) {
      queueBlockedEvent({
        host: firstPartyHost || reqHost,
        url: details.url,
        domain: getBaseDomain(reqHost) || reqHost,
        category: "TRACKING_CONTENT",
        action: "BLOCK",
        source: "SEED",
        cookiesBlocked: false,
        isPrivate
      });
      return { cancel: true };
    }

    if (config.enabled && isLockdownActive(isPrivate) &&
        !isLocalOrIpHost(reqHost) &&
        !isSiteExcepted(firstPartyHost, isPrivate) &&
        !isCompatibilitySite(firstPartyHost) &&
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
          !lookupSiteOverride(firstPartyHost, reqHost) &&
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
      const surrogate = (details.type === "script" && config.useSurrogates)
        ? getSurrogatePath(reqHost, reqParsed.pathname)
        : null;
      queueBlockedEvent({
        host: firstPartyHost,
        url: details.url,
        domain: decision.domain,
        category: decision.category,
        action: "BLOCK",
        source: surrogate ? "SURROGATE" : decision.source,
        cookiesBlocked: false,
        isPrivate
      });
      if (surrogate) {
        return { redirectUrl: browser.runtime.getURL(surrogate) };
      }
      return { cancel: true };
    }

    if (shouldCheckCnameCloak(details, reqHost, firstPartyHost)) {
      const cached = getCnameCacheEntry(reqHost, isPrivate);
      if (cached !== undefined) {
        const cnameDecision = evaluateCnameTarget(cached.canonicalName, reqHost, firstPartyHost, isPrivate);
        if (cnameDecision && cnameDecision.action === "BLOCK") {
          queueBlockedEvent({
            host: firstPartyHost,
            url: details.url,
            domain: reqHost,
            category: cnameDecision.category,
            action: "BLOCK",
            source: "CNAME",
            cookiesBlocked: false,
            isPrivate
          });
          if (details.type === "script" && config.useSurrogates) {
            const surrogate = getSurrogatePath(cnameDecision.cnameTarget, reqParsed.pathname);
            if (surrogate) {
              return { redirectUrl: browser.runtime.getURL(surrogate) };
            }
          }
          return { cancel: true };
        }
        return {};
      }
      return resolveCnameAsync(reqHost, isPrivate).then(canonical => {
        const cnameDecision = evaluateCnameTarget(canonical, reqHost, firstPartyHost, isPrivate);
        if (cnameDecision && cnameDecision.action === "BLOCK") {
          queueBlockedEvent({
            host: firstPartyHost,
            url: details.url,
            domain: reqHost,
            category: cnameDecision.category,
            action: "BLOCK",
            source: "CNAME",
            cookiesBlocked: false,
            isPrivate
          });
          if (details.type === "script" && config.useSurrogates) {
            const surrogate = getSurrogatePath(cnameDecision.cnameTarget, reqParsed.pathname);
            if (surrogate) {
              return { redirectUrl: browser.runtime.getURL(surrogate) };
            }
          }
          return { cancel: true };
        }
        return {};
      });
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

    let decision = decideRequest(reqHost, firstPartyHost, isPrivate);
    if (decision.action === "ALLOW" && shouldCheckCnameCloak(details, reqHost, firstPartyHost)) {
      const cached = getCnameCacheEntry(reqHost, isPrivate);
      if (cached !== undefined) {
        const cnameDecision = evaluateCnameTarget(cached.canonicalName, reqHost, firstPartyHost, isPrivate);
        if (cnameDecision) {
          decision = cnameDecision;
        }
      }
    }

    if (decision.action === "COOKIE_BLOCK") {
      const stripReferer = isDomainInSet(cookieOnlySet, decision.cnameTarget || reqHost) === null;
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
        !isSiteExcepted(firstPartyHost, isPrivate) &&
        !isCompatibilitySite(firstPartyHost) &&
        !isSameEntity(reqHost, firstPartyHost) &&
        !lookupSiteOverride(firstPartyHost, reqHost) &&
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

    if (config.enabled &&
        config.stripCrossSiteReferrers &&
        !isLocalOrIpHost(reqHost) &&
        !isSiteExcepted(firstPartyHost, isPrivate) &&
        !isCompatibilitySite(firstPartyHost) &&
        !isSameEntity(reqHost, firstPartyHost) &&
        isDomainInSet(cookieOnlySet, reqHost) === null) {
      const headers = details.requestHeaders || [];
      const filtered = headers.filter(h => !h.name || h.name.toLowerCase() !== "referer");
      if (filtered.length !== headers.length) {
        return { requestHeaders: filtered };
      }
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
    const reqParsed = safeParseUrl(details.url);
    if (!reqParsed) {
      return {};
    }
    const reqHost = reqParsed.hostname.toLowerCase();
    const firstPartyHost = details.type === "main_frame" ? reqHost : getFirstPartyHost(details);
    const isPrivate = details.incognito === true;

    const filterFirstPartyCookies = headers => {
      if (!config.enabled ||
          !config.stripFirstPartyTrackingCookies ||
          isLocalOrIpHost(reqHost) ||
          isSiteExcepted(firstPartyHost || reqHost, isPrivate) ||
          isCompatibilitySite(firstPartyHost || reqHost)) {
        return headers;
      }
      return headers.filter(h => {
        if (!h.name || h.name.toLowerCase() !== "set-cookie") {
          return true;
        }
        return !isFirstPartyTrackingCookieName(extractCookieNameFromHeader(h.value));
      });
    };

    if (details.type === "main_frame") {
      const headers = details.responseHeaders || [];
      const filtered = filterFirstPartyCookies(headers);
      if (filtered.length !== headers.length) {
        return { responseHeaders: filtered };
      }
      return {};
    }

    if (config.enabled && isHostQuarantined(reqHost, isPrivate)) {
      const headers = details.responseHeaders || [];
      const filtered = headers.filter(h => !h.name || !STRIP_RESPONSE_HEADERS.has(h.name.toLowerCase()));
      if (filtered.length !== headers.length) {
        return { responseHeaders: filtered };
      }
      return {};
    }

    let decision = decideRequest(reqHost, firstPartyHost, isPrivate);
    if (decision.action === "ALLOW" && shouldCheckCnameCloak(details, reqHost, firstPartyHost)) {
      const cached = getCnameCacheEntry(reqHost, isPrivate);
      if (cached !== undefined) {
        const cnameDecision = evaluateCnameTarget(cached.canonicalName, reqHost, firstPartyHost, isPrivate);
        if (cnameDecision) {
          decision = cnameDecision;
        }
      }
    }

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
        !isSiteExcepted(firstPartyHost, isPrivate) &&
        !isCompatibilitySite(firstPartyHost) &&
        !isSameEntity(reqHost, firstPartyHost) &&
        !lookupSiteOverride(firstPartyHost, reqHost) &&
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

    const headers = details.responseHeaders || [];
    const fpFiltered = filterFirstPartyCookies(headers);

    if (decision.action === "ALLOW" &&
        (hasTrackingSignal(details, true) || hasEtagSupercookieSignal(details))) {
      recordTrackingSighting(details, reqHost, firstPartyHost, "CROSS_SITE_TRACKING_COOKIES");
    }

    if (fpFiltered.length !== headers.length) {
      return { responseHeaders: fpFiltered };
    }

    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking", "responseHeaders"]
);

if (browser.cookies && browser.cookies.onChanged) {
  browser.cookies.onChanged.addListener(changeInfo => {
    if (!changeInfo || changeInfo.removed || !changeInfo.cookie) {
      return;
    }
    if (!config.enabled || !config.stripFirstPartyTrackingCookies) {
      return;
    }
    const cookie = changeInfo.cookie;
    if (!isFirstPartyTrackingCookieName(cookie.name)) {
      return;
    }
    const isPrivateCookie =
      typeof cookie.storeId === "string" && cookie.storeId.toLowerCase().includes("private");
    const cookieHost = (cookie.domain || "").replace(/^\./, "").toLowerCase();
    if (!cookieHost || isLocalOrIpHost(cookieHost) ||
        isSiteExcepted(cookieHost, isPrivateCookie) || isCompatibilitySite(cookieHost)) {
      return;
    }
    const details = {
      url: (cookie.secure ? "https://" : "http://") + cookieHost + (cookie.path || "/"),
      name: cookie.name,
      storeId: cookie.storeId
    };
    if (cookie.firstPartyDomain) {
      details.firstPartyDomain = cookie.firstPartyDomain;
    }
    if (cookie.partitionKey) {
      details.partitionKey = cookie.partitionKey;
    }
    try {
      browser.cookies.remove(details).catch(() => {});
    } catch (_err) {
      // Ignore cookie removal errors.
    }
  });
}

loadSeedList();
connectNativePort();
