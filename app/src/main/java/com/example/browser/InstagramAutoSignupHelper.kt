package com.example.browser

object InstagramAutoSignupHelper {

    fun isInstagramUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("instagram.com")
    }

    fun buildToggleFlagScript(enabled: Boolean, desktopMode: Boolean = false): String {
        return """
            (function() {
              try {
                window.__blastAutoSignupEnabled = $enabled;
                window.__blastDesktopMode = Boolean($desktopMode);
                if ($enabled && typeof window.__blastRunAutoStep === 'function') {
                  window.__blastRunAutoStep();
                }
              } catch (_) {}
            })();
        """.trimIndent()
    }

    fun buildInstallScript(enabled: Boolean, desktopMode: Boolean = false): String {
        return """
            (function() {
              try {
                window.__blastAutoSignupEnabled = $enabled;
                window.__blastDesktopMode = Boolean($desktopMode);
                try {
                  Object.defineProperty(window, '__blastAutoSignupEnabled', {
                    value: Boolean($enabled),
                    writable: true,
                    enumerable: false,
                    configurable: true
                  });
                } catch (_) {}
                try {
                  Object.defineProperty(window, '__blastDesktopMode', {
                    value: Boolean($desktopMode),
                    writable: true,
                    enumerable: false,
                    configurable: true
                  });
                } catch (_) {}
                if (window.__blastIgAutoInstalled) {
                  if ($enabled && typeof window.__blastRunAutoStep === 'function') {
                    window.__blastRunAutoStep();
                  }
                  return;
                }
                try {
                  Object.defineProperty(window, '__blastIgAutoInstalled', {
                    value: true,
                    writable: true,
                    enumerable: false,
                    configurable: true
                  });
                } catch (_) {
                  window.__blastIgAutoInstalled = true;
                }

                const elStateMap = new WeakMap();
                function getElState(el) {
                  let st = elStateMap.get(el);
                  if (!st) {
                    st = {};
                    elStateMap.set(el, st);
                  }
                  return st;
                }

                let bdayDoneUrl = '';
                let bdayDoneAt = 0;
                let otpRequestedKey = '';
                let agreeFirstReadyAt = 0;
                let agreeLastRect = null;
                let agreeLastClickedAt = 0;
                let errorReported = false;
                let observerAttached = false;
                let activeClickInFlight = false;
                let usernamePollInFlight = false;
                let desktopPwd = '';
                let desktopFullName = '';
                let desktopBday = null;
                let desktopSignupSubmittedAt = 0;
                let desktopDateInFlight = false;

                const BD_NAMES = [
                  "Tahmid Hasan", "Nusrat Jahan", "Tanvir Ahmed", "Farhana Akter",
                  "Rafiqul Islam", "Sadia Afrin", "Mehedi Hasan", "Tasnim Tabassum",
                  "Shakib Mahmud", "Mim Akter", "Rashedul Karim", "Sumaiya Rahman",
                  "Naimur Rahman", "Jannatul Ferdous", "Ariful Islam", "Mahmudul Hasan",
                  "Nadia Sultana", "Sabbir Hossain", "Lamia Islam", "Asifur Rahman",
                  "Fariha Tasnim", "Tariqul Islam", "Tanjila Khatun", "Kamrul Hasan",
                  "Sharmin Sultana", "Hasibul Islam", "Maliha Chowdhury", "Mushfiqur Rahman",
                  "Afia Anjum", "Shakil Ahmed", "Raisa Tabassum", "Imran Hossain",
                  "Nishat Tasnim", "Ashraful Alam", "Samira Khan", "Fahim Chowdhury",
                  "Tania Akter", "Rakibul Hasan", "Mehzabin Chowdhury", "Sohel Rana",
                  "Sabina Yasmin", "Jubayer Ahmed", "Nafisa Rahman", "Habibur Rahman",
                  "Ayesha Siddika", "Touhidul Islam", "Rima Akter", "Zahid Hasan",
                  "Monira Begum", "Saiful Islam", "Tahmina Akter", "Mahfuzur Rahman",
                  "Anika Tabassum", "Emon Hossain", "Puja Das", "Sajidul Haque",
                  "Rubaiya Islam", "Kawsar Ahmed", "Nabila Chowdhury", "Rezaul Karim"
                ];

                const GLOBAL_NAMES = [
                  "Ethan Miller", "Olivia Carter", "Liam Brooks", "Emma Collins",
                  "Noah Bennett", "Sophia Turner", "Lucas Hayes", "Ava Jenkins",
                  "Mason Foster", "Mia Reynolds", "Logan Cooper", "Amelia Parker",
                  "Caleb Morgan", "Harper Reed", "Owen Bailey", "Chloe Richardson",
                  "Dylan Howard", "Grace Peterson", "Nathan Price", "Lily Sanders",
                  "Ryan Mitchell", "Hannah Ross", "Julian Hughes", "Zoe Henderson",
                  "Isaac Ramirez", "Nora Coleman", "Leo Campbell", "Stella Flores",
                  "Adrian Morales", "Ruby Wallace", "Xavier Woods", "Clara Bryant",
                  "Gabriel Griffin", "Hazel Fisher", "Dominic Ortiz", "Elena Hayes",
                  "Julian Cruz", "Maya Chavez", "Sebastian Cook", "Aria Gomez",
                  "Connor Kelly", "Elena Murray", "Mateo Rivera", "Violet Diaz",
                  "Hunter Perry", "Audrey Long", "Christian Scott", "Savannah Green"
                ];

                function pickRandomBdName() {
                  let tz = '';
                  try {
                    tz = (Intl.DateTimeFormat().resolvedOptions().timeZone || '').toLowerCase();
                  } catch (_) {}
                  if (!tz || tz.includes('dhaka') || tz.includes('kolkata') || tz.includes('karachi')) {
                    return BD_NAMES[Math.floor(Math.random() * BD_NAMES.length)];
                  }
                  return GLOBAL_NAMES[Math.floor(Math.random() * GLOBAL_NAMES.length)];
                }

                function pickRandom6DigitPassword() {
                  const lower = 'abcdefghjkmnpqrstuvwxyz';
                  const upper = 'ABCDEFGHJKLMNPQRSTUVWXYZ';
                  const digits = '23456789';
                  const all = lower + upper + digits;
                  const len = 8 + Math.floor(Math.random() * 3);
                  const chars = [
                    upper[Math.floor(Math.random() * upper.length)],
                    lower[Math.floor(Math.random() * lower.length)],
                    digits[Math.floor(Math.random() * digits.length)]
                  ];
                  while (chars.length < len) {
                    chars.push(all[Math.floor(Math.random() * all.length)]);
                  }
                  for (let i = chars.length - 1; i > 0; i--) {
                    const j = Math.floor(Math.random() * (i + 1));
                    const tmp = chars[i];
                    chars[i] = chars[j];
                    chars[j] = tmp;
                  }
                  return chars.join('');
                }

                function pickRandomBirthday25To40() {
                  const now = new Date();
                  const minYear = now.getFullYear() - 38;
                  const maxYear = now.getFullYear() - 19;
                  const minDate = new Date(minYear, now.getMonth(), now.getDate() + 1);
                  const maxDate = new Date(maxYear, now.getMonth(), now.getDate());
                  const ts = minDate.getTime() + Math.random() * (maxDate.getTime() - minDate.getTime());
                  const d = new Date(ts);
                  const yyyy = d.getFullYear();
                  const mmNum = d.getMonth() + 1;
                  const ddNum = d.getDate();
                  const mm = String(mmNum).padStart(2, '0');
                  const dd = String(ddNum).padStart(2, '0');
                  return {
                    yyyy: yyyy,
                    mmNum: mmNum,
                    ddNum: ddNum,
                    mm: mm,
                    dd: dd,
                    iso: yyyy + '-' + mm + '-' + dd,
                    us: mm + '/' + dd + '/' + yyyy
                  };
                }

                function isHiddenByAncestor(el) {
                  let cur = el;
                  while (cur && cur !== document.body && cur !== document.documentElement) {
                    try {
                      if (cur.hasAttribute('hidden') || cur.hasAttribute('inert')) return true;
                      if (cur.getAttribute('aria-hidden') === 'true') return true;
                      const st = window.getComputedStyle(cur);
                      if (st.display === 'none' || st.visibility === 'hidden' || st.opacity === '0') {
                        return true;
                      }
                      if (st.overflow === 'hidden' || st.overflowX === 'hidden' || st.overflowY === 'hidden') {
                        const r = cur.getBoundingClientRect();
                        if (r && (r.width < 2 || r.height < 2)) return true;
                      }
                    } catch (_) {}
                    cur = cur.parentElement;
                  }
                  return false;
                }

                function isVisible(el) {
                  if (!el) return false;
                  try {
                    if (isHiddenByAncestor(el)) return false;
                    const rect = el.getBoundingClientRect();
                    if (!rect || rect.width < 4 || rect.height < 4) return false;
                    const vw = window.innerWidth || document.documentElement.clientWidth || 400;
                    if (rect.right <= 2 || rect.left >= vw - 2) return false;
                    return true;
                  } catch (_) {
                    return false;
                  }
                }

                function isElementPresent(el) {
                  if (!el) return false;
                  try {
                    if (el.closest('[aria-hidden="true"], [hidden], [inert]')) return false;
                    const style = window.getComputedStyle(el);
                    return style.display !== 'none' && style.visibility !== 'hidden';
                  } catch (_) {
                    return false;
                  }
                }

                function isDisabled(el) {
                  if (!el) return true;
                  try {
                    if (el.disabled === true || el.hasAttribute('disabled')) return true;
                    if (el.getAttribute('aria-disabled') === 'true') return true;
                    const disabledParent = el.closest('[aria-disabled="true"]');
                    if (disabledParent) return true;
                    const style = window.getComputedStyle(el);
                    if (style.pointerEvents === 'none') return true;
                  } catch (_) {}
                  return false;
                }

                function setReactValue(el, val) {
                  if (!el) return;
                  try {
                    const tag = (el.tagName || '').toUpperCase();
                    const proto = tag === 'SELECT'
                      ? HTMLSelectElement.prototype
                      : (tag === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype);
                    const desc = Object.getOwnPropertyDescriptor(proto, 'value');
                    if (el._valueTracker) {
                      el._valueTracker.setValue(val === '' ? '__blast_prev__' : '');
                    }
                    if (desc && desc.set) {
                      desc.set.call(el, val);
                    } else {
                      el.value = val;
                    }
                    el.dispatchEvent(new Event('input', { bubbles: true, cancelable: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true, cancelable: true }));
                  } catch (_) {}
                }

                function normalizeText(str) {
                  return (str || '').replace(/\s+/g, ' ').trim().toLowerCase();
                }

                function getVisibleTextOfNode(el) {
                  if (!el) return '';
                  return normalizeText(el.innerText || el.textContent || el.getAttribute('aria-label') || el.value || '');
                }

                function findClickableByText(candidates) {
                  const targets = candidates.map(function(c) { return c.toLowerCase(); });
                  const allButtons = document.querySelectorAll('button, [role="button"], a, [tabindex="0"], input[type="submit"], input[type="button"]');
                  const matches = [];

                  for (let i = 0; i < allButtons.length; i++) {
                    const el = allButtons[i];
                    const rawTc = (el.textContent || '').trim();
                    const al = el.getAttribute('aria-label') || '';
                    const val = el.value || '';
                    if (rawTc.length > 140 && !al && !val) continue;
                    if (!el.firstElementChild) {
                      const fastMatch = targets.indexOf(normalizeText(rawTc)) !== -1 ||
                        (al && targets.indexOf(normalizeText(al)) !== -1) ||
                        (val && targets.indexOf(normalizeText(val)) !== -1);
                      if (!fastMatch) continue;
                    }
                    if (!isVisible(el)) continue;
                    const txt = getVisibleTextOfNode(el);
                    if (targets.indexOf(txt) !== -1) {
                      matches.push(el);
                    }
                  }

                  if (matches.length === 0) {
                    const textNodes = document.querySelectorAll('span, div, p');
                    for (let i = 0; i < textNodes.length; i++) {
                      const node = textNodes[i];
                      const rawTc = (node.textContent || '').trim();
                      if (!rawTc || rawTc.length > 140) continue;
                      if (!node.firstElementChild && targets.indexOf(normalizeText(rawTc)) === -1) continue;
                      if (!isVisible(node)) continue;
                      const txt = normalizeText(node.innerText || rawTc);
                      if (targets.indexOf(txt) !== -1) {
                        const clickable = node.closest('button, [role="button"], a, [tabindex="0"]');
                        if (clickable && isVisible(clickable)) {
                          matches.push(clickable);
                        } else {
                          const parent = node.parentElement;
                          const targetEl = (parent && parent.getBoundingClientRect().height >= 24 && window.getComputedStyle(parent).cursor === 'pointer')
                            ? parent
                            : node;
                          const st = window.getComputedStyle(targetEl);
                          if (st.cursor === 'pointer' || targetEl.getBoundingClientRect().height >= 24) {
                            matches.push(targetEl);
                          }
                        }
                      }
                    }
                  }

                  if (matches.length === 0) return null;

                  // Prefer an enabled button currently in the vertical viewport & top-most under elementFromPoint
                  const vh = window.innerHeight || document.documentElement.clientHeight || 800;
                  for (let i = matches.length - 1; i >= 0; i--) {
                    const btn = matches[i];
                    if (isDisabled(btn)) continue;
                    const r = btn.getBoundingClientRect();
                    if (r.top >= 0 && r.bottom <= vh) {
                      const cx = Math.round(r.left + r.width / 2);
                      const cy = Math.round(r.top + r.height / 2);
                      const hit = document.elementFromPoint(cx, cy);
                      if (hit && (btn === hit || btn.contains(hit) || hit.contains(btn))) {
                        return btn;
                      }
                    }
                  }
                  for (let i = matches.length - 1; i >= 0; i--) {
                    if (!isDisabled(matches[i])) return matches[i];
                  }
                  return matches[matches.length - 1];
                }

                function dispatchSafeTouch(target, type, x, y) {
                  try {
                    if (typeof Touch === 'function' && typeof TouchEvent === 'function') {
                      const rx = Number((9.5 + Math.random() * 5.0).toFixed(1));
                      const ry = Number((9.5 + Math.random() * 5.0).toFixed(1));
                      const f = type === 'touchend' ? 0 : Number((0.36 + Math.random() * 0.34).toFixed(2));
                      const t = new Touch({
                        identifier: 1,
                        target: target,
                        clientX: x,
                        clientY: y,
                        screenX: x,
                        screenY: y,
                        pageX: x + (window.scrollX || 0),
                        pageY: y + (window.scrollY || 0),
                        radiusX: rx,
                        radiusY: ry,
                        rotationAngle: 0,
                        force: f
                      });
                      const touches = type === 'touchend' || type === 'touchcancel' ? [] : [t];
                      target.dispatchEvent(new TouchEvent(type, {
                        bubbles: true,
                        cancelable: true,
                        view: window,
                        touches: touches,
                        targetTouches: touches,
                        changedTouches: [t]
                      }));
                    }
                  } catch (_) {}
                }

                function performRealClick(el) {
                  if (!el) return false;
                  try {
                    const vh = window.innerHeight || document.documentElement.clientHeight || 800;
                    let rect = el.getBoundingClientRect();
                    if (rect.top < 0 || rect.bottom > vh) {
                      try { el.scrollIntoView({ block: 'center', inline: 'nearest' }); } catch (_) {}
                      rect = el.getBoundingClientRect();
                    }
                    const baseCx = rect.left + rect.width / 2;
                    const baseCy = rect.top + rect.height / 2;
                    const maxJx = Math.min(3, rect.width * 0.12);
                    const maxJy = Math.min(2, rect.height * 0.12);
                    const jx = (Math.random() * 2 - 1) * maxJx;
                    const jy = (Math.random() * 2 - 1) * maxJy;
                    let cx = Math.round(baseCx + jx);
                    let cy = Math.round(baseCy + jy);
                    let hit = document.elementFromPoint(cx, cy);
                    if (!hit || (el !== hit && !el.contains(hit))) {
                      cx = Math.round(baseCx);
                      cy = Math.round(baseCy);
                      hit = document.elementFromPoint(cx, cy);
                    }
                    const target = (hit && (el === hit || el.contains(hit))) ? hit : el;

                    try { el.focus({ preventScroll: true }); } catch (_) {}

                    const commonOpts = {
                      bubbles: true,
                      cancelable: true,
                      view: window,
                      clientX: cx,
                      clientY: cy
                    };

                    try {
                      target.dispatchEvent(new PointerEvent('pointerdown', Object.assign({ pointerId: 1, pointerType: 'touch', isPrimary: true }, commonOpts)));
                    } catch (_) {}
                    dispatchSafeTouch(target, 'touchstart', cx, cy);
                    try {
                      target.dispatchEvent(new MouseEvent('mousedown', commonOpts));
                    } catch (_) {}
                    try {
                      target.dispatchEvent(new PointerEvent('pointerup', Object.assign({ pointerId: 1, pointerType: 'touch', isPrimary: true }, commonOpts)));
                    } catch (_) {}
                    dispatchSafeTouch(target, 'touchend', cx, cy);
                    try {
                      target.dispatchEvent(new MouseEvent('mouseup', commonOpts));
                    } catch (_) {}

                    if (typeof target.click === 'function') {
                      target.click();
                    } else if (typeof el.click === 'function') {
                      el.click();
                    } else {
                      target.dispatchEvent(new MouseEvent('click', commonOpts));
                    }
                    return true;
                  } catch (_) {
                    try {
                      el.click();
                      return true;
                    } catch (__) {
                      return false;
                    }
                  }
                }

                let activeClickToken = 0;
                function clickWhenEnabled(btnTextCandidates, maxWaitMs, expectedScreenTerms, onDone) {
                  const myToken = ++activeClickToken;
                  activeClickInFlight = true;
                  const start = Date.now();
                  function attempt() {
                    if (!window.__blastAutoSignupEnabled || myToken !== activeClickToken) {
                      if (myToken === activeClickToken) activeClickInFlight = false;
                      if (onDone) onDone(false);
                      return;
                    }
                    const curText = detectActiveScreenText();
                    if (curText && curText.indexOf('create a username') !== -1) {
                      activeClickInFlight = false;
                      if (onDone) onDone(false);
                      return;
                    }
                    if (expectedScreenTerms && expectedScreenTerms.length > 0) {
                      let screenMatches = false;
                      for (let i = 0; i < expectedScreenTerms.length; i++) {
                        if (curText.indexOf(expectedScreenTerms[i]) !== -1) {
                          screenMatches = true;
                          break;
                        }
                      }
                      if (!screenMatches) {
                        activeClickInFlight = false;
                        if (onDone) onDone(false);
                        return;
                      }
                    }
                    const btn = findClickableByText(btnTextCandidates);
                    if (btn && !isDisabled(btn)) {
                      if (performRealClick(btn)) {
                        activeClickInFlight = false;
                        if (onDone) onDone(true);
                        return;
                      }
                    }
                    if (Date.now() - start < maxWaitMs) {
                      setTimeout(attempt, 160);
                    } else {
                      activeClickInFlight = false;
                      if (onDone) onDone(false);
                    }
                  }
                  attempt();
                }

                function getVisibleInputs() {
                  return Array.from(document.querySelectorAll('input')).filter(function(el) {
                    return el.type !== 'hidden' && isVisible(el);
                  });
                }

                function getInputInfoStr(el) {
                  if (!el) return '';
                  return (
                    (el.getAttribute('aria-label') || '') + ' ' +
                    (el.getAttribute('placeholder') || '') + ' ' +
                    (el.getAttribute('name') || '') + ' ' +
                    (el.getAttribute('id') || '') + ' ' +
                    (el.getAttribute('autocomplete') || '') + ' ' +
                    (el.getAttribute('data-testid') || '') + ' ' +
                    (el.type || '')
                  ).toLowerCase();
                }

                function findInputByHints(hints) {
                  const inputs = getVisibleInputs();
                  for (let i = 0; i < inputs.length; i++) {
                    const el = inputs[i];
                    const combined = getInputInfoStr(el);
                    for (let j = 0; j < hints.length; j++) {
                      if (combined.indexOf(hints[j]) !== -1) return el;
                    }
                  }
                  return inputs.length === 1 ? inputs[0] : (inputs[0] || null);
                }

                function findOtpInputStrict() {
                  const inputs = getVisibleInputs();
                  for (let i = 0; i < inputs.length; i++) {
                    const el = inputs[i];
                    const inf = getInputInfoStr(el);
                    if (/country|dial/.test(inf)) continue;
                    if (el.maxLength === 6 || /confirmation code|confirmation|otp|security code|verification code/.test(inf)) {
                      return el;
                    }
                  }
                  return null;
                }

                function detectActiveScreenText() {
                  const headings = document.querySelectorAll('h1, h2, [role="heading"], span, div');
                  const parts = [];
                  for (let i = 0; i < headings.length; i++) {
                    const el = headings[i];
                    if (el.children && el.children.length > 3) continue;
                    const rawTc = el.textContent ? String(el.textContent).trim() : '';
                    if (rawTc.length < 8 || rawTc.length > 180) continue;
                    if (!isVisible(el)) continue;
                    const t = normalizeText(el.innerText || rawTc);
                    if (t && t.length >= 8 && t.length <= 140) {
                      parts.push(t);
                      if (parts.length >= 24) break;
                    }
                  }
                  if (parts.length > 0) return parts.join(' | ');
                  return normalizeText(document.body ? document.body.innerText : '');
                }

                const stepCooldowns = {};
                function canRunStep(stepKey, cooldownMs) {
                  const now = Date.now();
                  if (stepCooldowns[stepKey] && (now - stepCooldowns[stepKey]) < cooldownMs) {
                    return false;
                  }
                  stepCooldowns[stepKey] = now;
                  return true;
                }

                function parseCssColor(cssColor) {
                  if (!cssColor || cssColor === 'none' || cssColor === 'transparent') return null;
                  const m = cssColor.match(/rgba?\(\s*(\d+(?:\.\d+)?)\s*[,\s]\s*(\d+(?:\.\d+)?)\s*[,\s]\s*(\d+(?:\.\d+)?)(?:\s*[,\/]\s*([0-9.]+%?))?/i);
                  if (m) {
                    if (m[4] !== undefined && parseFloat(m[4]) === 0) return null;
                    return [Math.round(parseFloat(m[1])), Math.round(parseFloat(m[2])), Math.round(parseFloat(m[3]))];
                  }
                  const hx6 = cssColor.trim().match(/^#([0-9a-f]{6})$/i);
                  if (hx6) {
                    const hex = hx6[1];
                    return [
                      parseInt(hex.slice(0, 2), 16),
                      parseInt(hex.slice(2, 4), 16),
                      parseInt(hex.slice(4, 6), 16)
                    ];
                  }
                  const hx3 = cssColor.trim().match(/^#([0-9a-f]{3})$/i);
                  if (hx3) {
                    const hex = hx3[1];
                    return [
                      parseInt(hex[0] + hex[0], 16),
                      parseInt(hex[1] + hex[1], 16),
                      parseInt(hex[2] + hex[2], 16)
                    ];
                  }
                  return null;
                }

                function isGreenColor(cssColor) {
                  const rgb = parseCssColor(cssColor);
                  if (!rgb) return false;
                  const r = rgb[0], g = rgb[1], b = rgb[2];
                  return g >= 75 && g > r + 15 && g > b + 10;
                }

                function isRedColor(cssColor) {
                  const rgb = parseCssColor(cssColor);
                  if (!rgb) return false;
                  const r = rgb[0], g = rgb[1], b = rgb[2];
                  return r >= 140 && r > g + 35 && r > b + 35;
                }

                function getFieldContainer(input) {
                  let best = input.parentElement || input;
                  let cur = input.parentElement;
                  for (let depth = 0; depth < 6 && cur && cur !== document.body; depth++) {
                    const hasNext = Array.from(cur.querySelectorAll('button, [role="button"]')).some(function(b) {
                      return normalizeText(b.innerText || b.textContent) === 'next';
                    });
                    if (hasNext) break;
                    best = cur;
                    cur = cur.parentElement;
                  }
                  return best;
                }

                function checkUsernameValidationState(input) {
                  if (!input) return 'loading';
                  if (input.getAttribute('aria-invalid') === 'true') return 'error';
                  const container = getFieldContainer(input);
                  if (!container) return 'loading';

                  const spinners = container.querySelectorAll('[role="progressbar"], [aria-busy="true"], [aria-label*="loading" i], [aria-label*="checking" i], [aria-label*="spinner" i]');
                  for (let i = 0; i < spinners.length; i++) {
                    if (isVisible(spinners[i])) return 'loading';
                  }

                  const containerText = normalizeText(container.innerText || '');
                  if (
                    containerText.indexOf("isn't available") !== -1 ||
                    containerText.indexOf('not available') !== -1 ||
                    containerText.indexOf('already') !== -1 ||
                    containerText.indexOf("can't use") !== -1 ||
                    containerText.indexOf('try another') !== -1 ||
                    containerText.indexOf('invalid') !== -1
                  ) {
                    return 'error';
                  }

                  const iconNodes = Array.from(container.querySelectorAll('svg, [role="img"], i, span, div, img'));
                  for (let i = 0; i < iconNodes.length; i++) {
                    const el = iconNodes[i];
                    if (el === input || !isVisible(el)) continue;

                    const label = normalizeText(
                      (el.getAttribute('aria-label') || '') + ' ' +
                      (el.getAttribute('title') || '') + ' ' +
                      (el.getAttribute('alt') || '')
                    );
                    if (label && (label.indexOf('loading') !== -1 || label.indexOf('checking') !== -1 || label.indexOf('spinner') !== -1)) {
                      return 'loading';
                    }
                    if (label && (label.indexOf('error') !== -1 || label.indexOf('invalid') !== -1 || label.indexOf('unavail') !== -1)) {
                      return 'error';
                    }
                    if (label && (label.indexOf('clear') !== -1 || label.indexOf('close') !== -1 || label.indexOf('delete') !== -1 || label.indexOf('remove') !== -1)) {
                      continue;
                    }
                    if (label && (label.indexOf('check') !== -1 || label.indexOf('valid') !== -1 || label.indexOf('avail') !== -1 || label.indexOf('tick') !== -1 || label.indexOf('success') !== -1 || label.indexOf('verified') !== -1 || label.indexOf('accept') !== -1)) {
                      return 'valid';
                    }

                    const tag = (el.tagName || '').toLowerCase();
                    if (tag === 'svg') {
                      const colorNodes = [el].concat(Array.from(el.querySelectorAll('path, circle, polyline, polygon, rect, line, g')));
                      if (el.parentElement) colorNodes.push(el.parentElement);
                      for (let j = 0; j < colorNodes.length; j++) {
                        const n = colorNodes[j];
                        try {
                          const attrFill = n.getAttribute && n.getAttribute('fill');
                          const attrStroke = n.getAttribute && n.getAttribute('stroke');
                          if (isGreenColor(attrFill) || isGreenColor(attrStroke)) return 'valid';
                          if (isRedColor(attrFill) || isRedColor(attrStroke)) return 'error';
                          const st = window.getComputedStyle(n);
                          if (isGreenColor(st.color) || isGreenColor(st.fill) || isGreenColor(st.stroke) || isGreenColor(st.backgroundColor)) {
                            return 'valid';
                          }
                          if (isRedColor(st.color) || isRedColor(st.fill) || isRedColor(st.stroke) || isRedColor(st.backgroundColor)) {
                            return 'error';
                          }
                        } catch (_) {}
                      }
                    } else {
                      try {
                        const rect = el.getBoundingClientRect();
                        if (rect.width <= 56 && rect.height <= 56) {
                          const st = window.getComputedStyle(el);
                          if (
                            isGreenColor(st.color) ||
                            isGreenColor(st.backgroundColor) ||
                            isGreenColor(st.borderColor) ||
                            isGreenColor(st.borderBottomColor)
                          ) {
                            return 'valid';
                          }
                          if (
                            isRedColor(st.color) ||
                            isRedColor(st.backgroundColor) ||
                            isRedColor(st.borderColor)
                          ) {
                            return 'error';
                          }
                        }
                      } catch (_) {}
                    }
                  }

                  return 'loading';
                }

                function readAutoBridgeState() {
                  try {
                    if (window.BlastAutoBridge && typeof window.BlastAutoBridge.getStateJson === 'function') {
                      const raw = window.BlastAutoBridge.getStateJson();
                      if (raw) return JSON.parse(raw);
                    }
                  } catch (_) {}
                  return { autoEnabled: false, phase: 'IDLE', igEmail: '', igUser: '', igOtp: '', igLastFilledOtp: '' };
                }

                function handleMobileScreen(pageText) {
                  if (pageText.indexOf("what's your mobile number") === -1 && pageText.indexOf("enter your mobile number") === -1) return false;
                  const signUpEmailBtn = findClickableByText(['sign up with email', 'sign up with email address']);
                  if (!signUpEmailBtn) return false;
                  if (canRunStep('mobile_to_email', 1200)) {
                    performRealClick(signUpEmailBtn);
                  }
                  return true;
                }

                function handleEmailScreen(pageText) {
                  if (pageText.indexOf("what's your email") === -1 && pageText.indexOf("enter your email") === -1) return false;
                  const input = findInputByHints(['email']);
                  if (!input) return true;
                  const st = getElState(input);
                  if (!st.emailHooked) {
                    st.emailHooked = true;
                    st.prevLen = (input.value || '').length;

                    st.triggerEmailNext = function() {
                      if (!window.__blastAutoSignupEnabled) return;
                      const val = (input.value || '').trim();
                      if (!val) return;
                      if (st.lastEmailSubmitted === val) return;
                      st.lastEmailSubmitted = val;
                      setTimeout(function() {
                        if (!window.__blastAutoSignupEnabled) return;
                        clickWhenEnabled(['next'], 3500, ["what's your email", 'enter your email']);
                      }, 220);
                    };

                    input.addEventListener('paste', function() {
                      setTimeout(st.triggerEmailNext, 160);
                    });

                    input.addEventListener('input', function(e) {
                      const val = input.value || '';
                      const trimmed = val.trim();
                      const prevLen = st.prevLen || 0;
                      st.prevLen = val.length;
                      if (trimmed.length === 0) {
                        st.lastEmailSubmitted = '';
                        return;
                      }
                      if (!window.__blastAutoSignupEnabled) return;
                      const isPasteType = e && (e.inputType === 'insertFromPaste' || e.inputType === 'insertReplacementText');
                      const looksLikeEmail = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(trimmed);
                      const jumped = (val.length - prevLen) >= 3;
                      if (isPasteType || (looksLikeEmail && (jumped || prevLen === 0))) {
                        st.triggerEmailNext();
                      }
                    });
                  }

                  const bridge = readAutoBridgeState();
                  if (bridge.autoEnabled && bridge.igEmail && !st.bridgeEmailApplied) {
                    const targetEmail = bridge.igEmail.trim();
                    if (targetEmail && (input.value || '').trim() !== targetEmail) {
                      st.bridgeEmailApplied = true;
                      setReactValue(input, targetEmail);
                    }
                  }

                  const curEmail = (input.value || '').trim();
                  if (/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(curEmail) && st.lastEmailSubmitted !== curEmail && canRunStep('email_fallback', 1500)) {
                    st.triggerEmailNext();
                  }
                  return true;
                }

                function handleCodeScreen(pageText, fullBodyLower) {
                  const desktopMode = Boolean(window.__blastDesktopMode);
                  const visibleInputsNow = desktopMode ? getDesktopInputs() : getVisibleInputs();
                  const hasPwdNow = visibleInputsNow.some(function(el) { return (el.type || '').toLowerCase() === 'password'; });
                  const hasUserNow = visibleInputsNow.some(function(el) { return getInputInfoStr(el).indexOf('username') !== -1; });
                  if (hasPwdNow && (desktopMode || hasUserNow)) return false;

                  const combinedText = (pageText || '') + ' ' + (fullBodyLower || '');
                  const strictOtp = desktopMode ? findDesktopOtpInput() : findOtpInputStrict();
                  const isMobileOtp = (pageText || '').indexOf('enter the confirmation code') !== -1;
                  const notMobileOrEmailWizard = combinedText.indexOf("what's your mobile number") === -1 &&
                    combinedText.indexOf("what's your email") === -1;
                  const isDesktopOtp = notMobileOrEmailWizard && (
                    combinedText.indexOf('enter confirmation code') !== -1 ||
                    combinedText.indexOf('enter the 6-digit code') !== -1 ||
                    (combinedText.indexOf('confirmation code') !== -1 && !!strictOtp) ||
                    (combinedText.indexOf('sent to') !== -1 && !!strictOtp) ||
                    !!strictOtp
                  );
                  if (!isMobileOtp && !isDesktopOtp) return false;

                  const input = strictOtp || (isMobileOtp ? findInputByHints(['confirmation', 'code', 'otp', 'tel', 'number', 'text']) : null);
                  if (!input) return true;
                  const st = getElState(input);

                  if (desktopMode || (!isMobileOtp && isDesktopOtp)) {
                    if (!st.desktopCodeHooked) {
                      st.desktopCodeHooked = true;
                      st.submitDesktopCode = function() {
                        if (!window.__blastAutoSignupEnabled) return;
                        const digits = (input.value || '').replace(/\D/g, '');
                        if (digits.length < 6) {
                          st.lastCodeSubmitted = '';
                          st.continueClickedOnce = false;
                          return;
                        }
                        const code6 = digits.slice(0, 6);
                        if (st.lastCodeSubmitted === code6 && st.continueClickedOnce) {
                          if (!st.continueClickedAt || (Date.now() - st.continueClickedAt) < 4000) return;
                        }
                        const btn = findDesktopContinueButton();
                        if (btn && isEnabledDesktop(btn)) {
                          st.lastCodeSubmitted = code6;
                          st.continueClickedOnce = true;
                          st.continueClickedAt = Date.now();
                          try {
                            if (window.BlastAutoBridge && typeof window.BlastAutoBridge.markOtpFilled === 'function') {
                              window.BlastAutoBridge.markOtpFilled(code6);
                            }
                          } catch (_) {}
                          performRealClick(btn);
                        }
                      };
                      input.addEventListener('paste', function() {
                        st.otpFillTimestamp = Date.now();
                        setTimeout(st.submitDesktopCode, 300);
                      });
                      input.addEventListener('input', function() {
                        const digits = (input.value || '').replace(/\D/g, '');
                        if (digits.length >= 6) {
                          if (!st.otpFillTimestamp) st.otpFillTimestamp = Date.now();
                          setTimeout(st.submitDesktopCode, 320);
                        } else {
                          st.continueClickedOnce = false;
                          st.lastCodeSubmitted = '';
                        }
                      });
                    }

                    const bridge = readAutoBridgeState();
                    if (bridge.autoEnabled && bridge.igEmail) {
                      const bridgeOtp = (bridge.igOtp || '').replace(/\D/g, '');
                      if (bridgeOtp.length === 6) {
                        const curDigits = (input.value || '').replace(/\D/g, '');
                        if (st.lastFilledOtp !== bridgeOtp || curDigits !== bridgeOtp) {
                          fillOtpDesktop(input, bridgeOtp);
                          st.lastFilledOtp = bridgeOtp;
                          st.continueClickedOnce = false;
                          st.otpFillTimestamp = Date.now();
                          try {
                            if (window.BlastAutoBridge && typeof window.BlastAutoBridge.markOtpFilled === 'function') {
                              window.BlastAutoBridge.markOtpFilled(bridgeOtp);
                            }
                          } catch (_) {}
                          setTimeout(function() {
                            if (window.__blastAutoSignupEnabled && typeof st.submitDesktopCode === 'function') {
                              st.submitDesktopCode();
                            }
                          }, 320);
                          return true;
                        }
                        if (!st.otpFillTimestamp) st.otpFillTimestamp = Date.now();
                        if ((Date.now() - st.otpFillTimestamp) >= 300) {
                          st.submitDesktopCode();
                        }
                        return true;
                      } else if (bridge.phase === 'IG_SIGNUP' && otpRequestedKey !== bridge.igEmail) {
                        otpRequestedKey = bridge.igEmail;
                        try {
                          if (window.BlastAutoBridge && typeof window.BlastAutoBridge.requestOtp === 'function') {
                            window.BlastAutoBridge.requestOtp();
                          }
                        } catch (_) {}
                        return true;
                      }
                    }

                    const manualDigits = (input.value || '').replace(/\D/g, '');
                    if (manualDigits.length >= 6) {
                      if (!st.otpFillTimestamp) st.otpFillTimestamp = Date.now();
                      if ((Date.now() - st.otpFillTimestamp) >= 300) {
                        st.submitDesktopCode();
                      }
                    }
                    return true;
                  }

                  if (!st.codeHooked) {
                    st.codeHooked = true;

                    st.checkCodeAndSubmit = function() {
                      if (!window.__blastAutoSignupEnabled) return;
                      const digits = (input.value || '').replace(/\D/g, '');
                      if (digits.length < 6) {
                        st.lastCodeSubmitted = '';
                        return;
                      }
                      const code6 = digits.slice(0, 6);
                      if (st.lastCodeSubmitted === code6) return;
                      st.lastCodeSubmitted = code6;
                      try {
                        if (window.BlastAutoBridge && typeof window.BlastAutoBridge.markOtpFilled === 'function') {
                          window.BlastAutoBridge.markOtpFilled(code6);
                        }
                      } catch (_) {}
                      setTimeout(function() {
                        if (!window.__blastAutoSignupEnabled) return;
                        clickWhenEnabled(
                          ['next', 'continue', 'confirm', 'verify', 'submit'],
                          3500,
                          ['enter the confirmation code', 'enter confirmation code', 'confirmation code', 'enter the 6-digit code', 'sent to']
                        );
                      }, 220);
                    };

                    input.addEventListener('paste', function() {
                      setTimeout(st.checkCodeAndSubmit, 160);
                    });
                    input.addEventListener('input', st.checkCodeAndSubmit);
                    input.addEventListener('keyup', st.checkCodeAndSubmit);
                  }

                  const bridge = readAutoBridgeState();
                  if (bridge.autoEnabled && bridge.igEmail) {
                    const bridgeOtp = (bridge.igOtp || '').replace(/\D/g, '');
                    if (bridgeOtp.length === 6) {
                      if ((input.value || '').replace(/\D/g, '') !== bridgeOtp) {
                        setReactValue(input, bridgeOtp);
                        ['keydown', 'keypress', 'keyup'].forEach(function(evName) {
                          try { input.dispatchEvent(new Event(evName, { bubbles: true, cancelable: true })); } catch (_) {}
                        });
                      }
                    } else if (bridge.phase === 'IG_SIGNUP' && otpRequestedKey !== bridge.igEmail) {
                      otpRequestedKey = bridge.igEmail;
                      try {
                        if (window.BlastAutoBridge && typeof window.BlastAutoBridge.requestOtp === 'function') {
                          window.BlastAutoBridge.requestOtp();
                        }
                      } catch (_) {}
                      return true;
                    }
                  }

                  const curDigits = (input.value || '').replace(/\D/g, '');
                  if (curDigits.length >= 6 && st.lastCodeSubmitted !== curDigits.slice(0, 6)) {
                    st.checkCodeAndSubmit();
                  }
                  return true;
                }

                function handlePasswordScreen(pageText) {
                  if (pageText.indexOf('create a password') === -1) return false;
                  const input = findInputByHints(['password']);
                  if (!input) return true;
                  const st = getElState(input);
                  const val = (input.value || '').trim();
                  if ((!st.pwdDone || val.length < 6) && canRunStep('password_fill', 1800)) {
                    st.pwdDone = true;
                    stepCooldowns['password_next_retry'] = Date.now();
                    const pwd = pickRandom6DigitPassword();
                    setReactValue(input, pwd);
                    setTimeout(function() {
                      if (!window.__blastAutoSignupEnabled) return;
                      clickWhenEnabled(['next'], 3500, ['create a password']);
                    }, 260);
                  } else if (st.pwdDone && val.length >= 6 && canRunStep('password_next_retry', 3200)) {
                    clickWhenEnabled(['next'], 2000, ['create a password']);
                  }
                  return true;
                }

                const MONTH_NAMES_FULL = [
                  'january', 'february', 'march', 'april', 'may', 'june',
                  'july', 'august', 'september', 'october', 'november', 'december'
                ];
                const MONTH_NAMES_SHORT = [
                  'jan', 'feb', 'mar', 'apr', 'may', 'jun',
                  'jul', 'aug', 'sep', 'oct', 'nov', 'dec'
                ];

                function matchSelectMonthOption(opts, bday) {
                  const fullTarget = MONTH_NAMES_FULL[bday.mmNum - 1];
                  const shortTarget = MONTH_NAMES_SHORT[bday.mmNum - 1];
                  return opts.find(function(o) {
                    const txt = normalizeText(o.text || '');
                    const v = normalizeText(o.value || '');
                    return txt === fullTarget || txt === shortTarget ||
                      v === fullTarget || v === shortTarget ||
                      v === String(bday.mmNum) || v === bday.mm || v === String(bday.mmNum - 1);
                  }) || opts[bday.mmNum] || opts[bday.mmNum - 1];
                }

                function handleBirthdayScreen(pageText) {
                  const hasBirthdayHeading = pageText.indexOf("what's your birthday") !== -1 ||
                    pageText.indexOf('add your birthday') !== -1;
                  if (!hasBirthdayHeading) return false;
                  if (bdayDoneUrl === location.href && bdayDoneAt && (Date.now() - bdayDoneAt) < 15000) {
                    return true;
                  }
                  if (!canRunStep('birthday_fill', 2000)) return true;

                  const bday = pickRandomBirthday25To40();
                  let applied = false;

                  const dateInputs = Array.from(document.querySelectorAll('input[type="date"]'));
                  for (let i = 0; i < dateInputs.length; i++) {
                    const el = dateInputs[i];
                    if (isElementPresent(el)) {
                      setReactValue(el, bday.iso);
                      try { el.dispatchEvent(new Event('blur', { bubbles: true })); } catch (_) {}
                      applied = true;
                    }
                  }

                  if (!applied) {
                    const visCheck = window.__blastDesktopMode ? desktopVisible : isVisible;
                    const selects = Array.from(document.querySelectorAll('select')).filter(visCheck);
                    if (selects.length >= 3) {
                      selects.forEach(function(sel) {
                        const opts = Array.from(sel.options || []);
                        const selInfo = getInputInfoStr(sel);
                        const hasYear = selInfo.indexOf('year') !== -1 || opts.some(function(o) { return /^(19\d\d|20\d\d)$/.test((o.value || o.text || '').trim()); });
                        const hasMonthName = selInfo.indexOf('month') !== -1 || opts.some(function(o) { return /january|february|jan|feb/i.test((o.text || '').trim()); });
                        if (hasYear) {
                          const targetOpt = opts.find(function(o) { return (o.value || '').trim() === String(bday.yyyy) || (o.text || '').trim() === String(bday.yyyy); });
                          if (targetOpt) setReactValue(sel, targetOpt.value);
                        } else if (hasMonthName || opts.length === 12 || (opts.length === 13 && !opts[0].value)) {
                          const targetOpt = matchSelectMonthOption(opts, bday);
                          if (targetOpt) setReactValue(sel, targetOpt.value);
                        } else {
                          const targetOpt = opts.find(function(o) {
                            const v = (o.value || '').trim();
                            const t = (o.text || '').trim();
                            return v === String(bday.ddNum) || v === bday.dd || t === String(bday.ddNum) || t === bday.dd;
                          });
                          if (targetOpt) setReactValue(sel, targetOpt.value);
                        }
                      });
                      applied = true;
                    }
                  }

                  if (!applied && window.__blastDesktopMode) {
                    const ds = selectDesktopDates(bday);
                    if (ds === 'done') applied = true;
                  }

                  if (!applied) {
                    const bInput = findInputByHints(['birthday', 'birth', 'date', 'mm/dd']);
                    if (bInput) {
                      setReactValue(bInput, bInput.type === 'date' ? bday.iso : bday.us);
                      applied = true;
                    }
                  }

                  if (applied) {
                    bdayDoneUrl = location.href;
                    bdayDoneAt = Date.now();
                    setTimeout(function() {
                      if (!window.__blastAutoSignupEnabled) return;
                      if (window.__blastDesktopMode) {
                        const nextBtn = findDesktopContinueButton();
                        if (nextBtn && isEnabledDesktop(nextBtn)) performRealClick(nextBtn);
                      } else {
                        clickWhenEnabled(['next'], 3500, ["what's your birthday", 'add your birthday']);
                      }
                    }, 400);
                  }
                  return true;
                }

                function handleNameScreen(pageText) {
                  if (pageText.indexOf("what's your name") === -1) return false;
                  const input = findInputByHints(['full name', 'name']);
                  if (!input) return true;
                  const st = getElState(input);
                  const val = (input.value || '').trim();
                  if ((!st.nameDone || val.length === 0) && canRunStep('name_fill', 1800)) {
                    st.nameDone = true;
                    stepCooldowns['name_next_retry'] = Date.now();
                    const bdName = pickRandomBdName();
                    setReactValue(input, bdName);
                    setTimeout(function() {
                      if (!window.__blastAutoSignupEnabled) return;
                      clickWhenEnabled(['next'], 3500, ["what's your name"]);
                    }, 260);
                  } else if (st.nameDone && val.length > 0 && canRunStep('name_next_retry', 3200)) {
                    clickWhenEnabled(['next'], 2000, ["what's your name"]);
                  }
                  return true;
                }

                function handleUsernameScreen(pageText) {
                  if (pageText.indexOf('create a username') === -1) return false;
                  activeClickToken++;
                  activeClickInFlight = false;

                  const input = findInputByHints(['username']);
                  if (!input) return true;
                  const st = getElState(input);

                  if (!st.usernameHooked) {
                    st.usernameHooked = true;
                    st.userRealInput = false;
                    st.prevLen = 0;

                    const isCurrentlyOnUsernameScreen = function() {
                      return detectActiveScreenText().indexOf('create a username') !== -1;
                    };

                    st.startUsernamePoll = function() {
                      if (!window.__blastAutoSignupEnabled) return;
                      if (!st.userRealInput) return;
                      if (!isCurrentlyOnUsernameScreen()) return;
                      const targetVal = (input.value || '').trim();
                      if (!targetVal) return;
                      if (st.lastUserSubmitted === targetVal && st.usernamePollTimer) return;
                      if (st.usernamePollTimer) {
                        clearTimeout(st.usernamePollTimer);
                        st.usernamePollTimer = null;
                      }
                      usernamePollInFlight = true;
                      const startedAt = Date.now();
                      let validFirstSeenAt = 0;

                      function pollCheckmark() {
                        if (!window.__blastAutoSignupEnabled || !st.userRealInput || !isCurrentlyOnUsernameScreen()) {
                          st.usernamePollTimer = null;
                          usernamePollInFlight = false;
                          return;
                        }
                        if (!document.body || !document.body.contains(input)) {
                          st.usernamePollTimer = null;
                          usernamePollInFlight = false;
                          return;
                        }
                        const currentVal = (input.value || '').trim();
                        if (!currentVal || currentVal !== targetVal) {
                          st.usernamePollTimer = null;
                          usernamePollInFlight = false;
                          return;
                        }

                        const elapsed = Date.now() - startedAt;
                        const status = checkUsernameValidationState(input);
                        if (status === 'error') {
                          validFirstSeenAt = 0;
                          st.lastUserSubmitted = '';
                          st.usernamePollTimer = null;
                          usernamePollInFlight = false;
                          return;
                        }

                        if (status !== 'valid') {
                          validFirstSeenAt = 0;
                        } else if (elapsed >= 600 && validFirstSeenAt === 0) {
                          validFirstSeenAt = Date.now();
                        }

                        const nextBtn = findClickableByText(['next']);
                        const nextReady = nextBtn && !isDisabled(nextBtn);

                        if (
                          elapsed >= 600 &&
                          status === 'valid' &&
                          validFirstSeenAt > 0 &&
                          (Date.now() - validFirstSeenAt) >= 150 &&
                          nextReady
                        ) {
                          st.lastUserSubmitted = currentVal;
                          st.usernamePollTimer = null;
                          usernamePollInFlight = false;
                          performRealClick(nextBtn);
                          return;
                        }

                        if (elapsed < 25000) {
                          st.usernamePollTimer = setTimeout(pollCheckmark, 150);
                        } else {
                          st.usernamePollTimer = null;
                          usernamePollInFlight = false;
                        }
                      }

                      st.usernamePollTimer = setTimeout(pollCheckmark, 450);
                    };

                    const scheduleFromUserInput = function() {
                      if (!window.__blastAutoSignupEnabled) return;
                      if (!st.userRealInput) return;
                      if (!isCurrentlyOnUsernameScreen()) return;
                      const val = (input.value || '').trim();
                      if (!val) {
                        st.lastUserSubmitted = '';
                        if (st.usernamePollTimer) {
                          clearTimeout(st.usernamePollTimer);
                          st.usernamePollTimer = null;
                        }
                        usernamePollInFlight = false;
                        return;
                      }
                      if (st.debounceTimer) {
                        clearTimeout(st.debounceTimer);
                      }
                      st.debounceTimer = setTimeout(function() {
                        if (!window.__blastAutoSignupEnabled || !st.userRealInput || !isCurrentlyOnUsernameScreen()) return;
                        const settled = (input.value || '').trim();
                        if (!settled) return;
                        if (st.lastUserSubmitted === settled) return;
                        st.startUsernamePoll();
                      }, 320);
                    };

                    input.addEventListener('paste', function(e) {
                      if (e && e.isTrusted === false) return;
                      if (!isCurrentlyOnUsernameScreen()) return;
                      st.userRealInput = true;
                      st.lastUserSubmitted = '';
                      setTimeout(scheduleFromUserInput, 120);
                    });

                    input.addEventListener('beforeinput', function(e) {
                      if (!e || e.isTrusted !== true) return;
                      if (!isCurrentlyOnUsernameScreen()) return;
                      if (e.inputType && e.inputType.indexOf('delete') !== -1) return;
                      st.userRealInput = true;
                    });

                    input.addEventListener('input', function(e) {
                      if (!e || e.isTrusted !== true) return;
                      if (!isCurrentlyOnUsernameScreen()) return;
                      const val = input.value || '';
                      const trimmed = val.trim();
                      st.prevLen = val.length;

                      if (trimmed.length === 0) {
                        st.lastUserSubmitted = '';
                        if (st.usernamePollTimer) {
                          clearTimeout(st.usernamePollTimer);
                          st.usernamePollTimer = null;
                        }
                        usernamePollInFlight = false;
                        return;
                      }
                      if (e.inputType && e.inputType.indexOf('delete') !== -1 && !st.userRealInput) {
                        return;
                      }
                      st.userRealInput = true;
                      if (!window.__blastAutoSignupEnabled) return;
                      st.lastUserSubmitted = '';
                      scheduleFromUserInput();
                    });

                    input.addEventListener('compositionend', function(e) {
                      if (!e || e.isTrusted !== true) return;
                      if (!isCurrentlyOnUsernameScreen()) return;
                      if (!window.__blastAutoSignupEnabled) return;
                      if ((input.value || '').trim().length > 0) {
                        st.userRealInput = true;
                        st.lastUserSubmitted = '';
                        scheduleFromUserInput();
                      }
                    });
                  }

                  const bridge = readAutoBridgeState();
                  if (bridge.autoEnabled && bridge.igUser) {
                    const targetUser = bridge.igUser.trim();
                    if (targetUser && !st.bridgeUserApplied) {
                      st.bridgeUserApplied = true;
                      st.userRealInput = true;
                      st.lastUserSubmitted = '';
                      setReactValue(input, targetUser);
                      try { input.dispatchEvent(new Event('blur', { bubbles: true })); } catch (_) {}
                      if (typeof st.startUsernamePoll === 'function') {
                        st.startUsernamePoll();
                      }
                      return true;
                    }
                  }

                  if (!st.userRealInput) {
                    if ((input.value || '').length > 0) {
                      setReactValue(input, '');
                      try { input.focus(); } catch (_) {}
                    } else if (!st.usernameFocusedOnce) {
                      st.usernameFocusedOnce = true;
                      try { input.focus(); } catch (_) {}
                    }
                    if (!st.fastClearTimer) {
                      let checks = 0;
                      const fastClear = function() {
                        st.fastClearTimer = null;
                        if (!window.__blastAutoSignupEnabled || st.userRealInput) return;
                        if (!document.body || !document.body.contains(input)) return;
                        if (detectActiveScreenText().indexOf('create a username') === -1) return;
                        if ((input.value || '').length > 0) {
                          setReactValue(input, '');
                          try { input.focus(); } catch (_) {}
                        }
                        checks++;
                        if (checks < 25) {
                          st.fastClearTimer = setTimeout(fastClear, 120);
                        }
                      };
                      st.fastClearTimer = setTimeout(fastClear, 120);
                    }
                    return true;
                  }

                  return true;
                }

                function findAgreeButtonMobile() {
                  const direct = findClickableByText(['i agree', 'i agree.']);
                  if (direct && !isDisabled(direct)) return direct;

                  const all = document.querySelectorAll('button, [role="button"], a, [tabindex="0"], input[type="submit"], input[type="button"], div, span');
                  for (let i = all.length - 1; i >= 0; i--) {
                    const el = all[i];
                    const raw = (el.textContent || el.getAttribute('aria-label') || el.value || '').replace(/\s+/g, ' ').trim();
                    if (!raw || raw.length > 24) continue;
                    const low = raw.toLowerCase();
                    if (low !== 'i agree' && low !== 'i agree.' && !(low.indexOf('i agree') === 0 && low.length <= 16)) {
                      continue;
                    }
                    const target = el.closest('button, [role="button"], a, [tabindex="0"], input[type="submit"]') || el;
                    if (!isVisible(target) || isDisabled(target)) continue;
                    return target;
                  }
                  return null;
                }

                function handleAgreeScreen(pageText, fullBodyLower) {
                  const combined = (pageText || '') + ' ' + (fullBodyLower || '');
                  if (
                    combined.indexOf('create a username') !== -1 ||
                    combined.indexOf('create a password') !== -1 ||
                    combined.indexOf('enter the confirmation code') !== -1 ||
                    combined.indexOf('enter confirmation code') !== -1
                  ) {
                    agreeFirstReadyAt = 0;
                    agreeLastRect = null;
                    return false;
                  }

                  const agreeBtn = findAgreeButtonMobile();
                  const hasAgreeTerms = combined.indexOf('agree to instagram') !== -1 ||
                    combined.indexOf('terms and policies') !== -1 ||
                    combined.indexOf('by tapping i agree') !== -1 ||
                    (combined.indexOf('terms') !== -1 && combined.indexOf('privacy policy') !== -1 && (!!agreeBtn || combined.indexOf('i agree') !== -1)) ||
                    (!!agreeBtn && combined.indexOf('instagram') !== -1);
                  if (!hasAgreeTerms || !agreeBtn) {
                    agreeFirstReadyAt = 0;
                    agreeLastRect = null;
                    return false;
                  }

                  const now = Date.now();
                  if (agreeLastClickedAt && (now - agreeLastClickedAt) < 2600) {
                    return true;
                  }

                  try {
                    if (
                      agreeBtn.getAttribute('aria-busy') === 'true' ||
                      agreeBtn.querySelector('[role="progressbar"], [aria-label*="loading" i], [aria-busy="true"]')
                    ) {
                      return true;
                    }
                  } catch (_) {}

                  let r = agreeBtn.getBoundingClientRect();
                  const vh = window.innerHeight || document.documentElement.clientHeight || 800;
                  if (r.top < 10 || r.bottom > vh - 4) {
                    try { agreeBtn.scrollIntoView({ block: 'center', inline: 'nearest' }); } catch (_) {}
                    r = agreeBtn.getBoundingClientRect();
                  }

                  if (!agreeFirstReadyAt) {
                    agreeFirstReadyAt = now;
                    setTimeout(function() {
                      if (window.__blastAutoSignupEnabled) runStep();
                    }, 180);
                    return true;
                  }
                  if (now - agreeFirstReadyAt < 150) {
                    return true;
                  }

                  activeClickToken++;
                  activeClickInFlight = false;
                  agreeLastClickedAt = now;
                  agreeFirstReadyAt = 0;
                  agreeLastRect = null;
                  performRealClick(agreeBtn);
                  try { agreeBtn.click(); } catch (_) {}
                  return true;
                }

                function desktopVisible(el) {
                  if (!el || !el.isConnected) return false;
                  try {
                    if (!el.getClientRects().length) return false;
                    const s = window.getComputedStyle(el);
                    return s.display !== 'none' && s.visibility !== 'hidden';
                  } catch (_) {
                    return false;
                  }
                }

                function getDesktopInputs() {
                  return Array.from(document.querySelectorAll('input')).filter(function(el) {
                    return el.type !== 'hidden' && desktopVisible(el) && !el.disabled;
                  });
                }

                function isEnabledDesktop(el) {
                  if (!el) return false;
                  try {
                    if (el.disabled || el.hasAttribute('disabled')) return false;
                    if (el.getAttribute('aria-disabled') === 'true') return false;
                    const disabledParent = el.closest('[aria-disabled="true"]');
                    if (disabledParent) return false;
                    return true;
                  } catch (_) {
                    return false;
                  }
                }

                function fastFillDesktop(el, value) {
                  if (!el || el.disabled) return false;
                  const text = String(value);
                  if ((el.value || '') === text) return true;
                  try { el.focus(); } catch (_) {}
                  try {
                    if (el._valueTracker) {
                      el._valueTracker.setValue(text === '' ? '__blast_prev__' : '');
                    }
                  } catch (_) {}
                  try {
                    const desc = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
                    if (desc && desc.set) {
                      desc.set.call(el, text);
                    } else {
                      el.value = text;
                    }
                    el.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
                  } catch (_) {
                    el.value = text;
                  }
                  return true;
                }

                function fillOtpDesktop(el, value) {
                  if (!el || !desktopVisible(el)) return false;
                  const text = String(value);
                  try { el.focus(); } catch (_) {}
                  try {
                    if (el._valueTracker) {
                      el._valueTracker.setValue(text === '' ? '__blast_prev__' : '');
                    }
                  } catch (_) {}
                  try {
                    const desc = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
                    if (desc && desc.set) {
                      desc.set.call(el, text);
                    } else {
                      el.value = text;
                    }
                    ['input', 'change', 'keydown', 'keyup', 'keypress'].forEach(function(eventName) {
                      try { el.dispatchEvent(new Event(eventName, { bubbles: true, composed: true })); } catch (_) {}
                    });
                  } catch (_) {
                    el.value = text;
                  }
                  return true;
                }

                function findDesktopOtpInput() {
                  const list = getDesktopInputs();
                  return list.find(function(el) {
                    const inf = getInputInfoStr(el);
                    if (/country|dial|password|email|username|full name|full_name|fullname/.test(inf)) return false;
                    return el.maxLength === 6 || /confirmation code|confirmation|otp|security code|verification code|\bcode\b/i.test(inf);
                  }) || null;
                }

                function findDesktopSubmitButton() {
                  const buttons = Array.from(document.querySelectorAll(
                    'button[type="submit"], input[type="submit"], button, [role="button"], div[tabindex="0"]'
                  )).filter(function(el) {
                    return desktopVisible(el) && isEnabledDesktop(el);
                  });
                  const reSubmit = /^(submit|sign up|continue|next|confirm|verify)$/i;
                  return buttons.find(function(el) {
                    const label = (
                      (el.innerText || el.textContent || '') + ' ' +
                      (el.value || '') + ' ' +
                      (el.getAttribute('aria-label') || '')
                    ).replace(/\s+/g, ' ').trim().toLowerCase();
                    return reSubmit.test(label);
                  }) || null;
                }

                function findDesktopContinueButton() {
                  const candidates = Array.from(document.querySelectorAll(
                    'button, div[role="button"], div[tabindex="0"], a[role="button"], input[type="submit"]'
                  )).filter(function(el) {
                    return desktopVisible(el) && isEnabledDesktop(el);
                  });
                  const reBtnLabel = /^(continue|confirm|verify|submit|next)$/i;
                  const exactMatches = candidates.filter(function(el) {
                    const txt = (el.innerText || el.textContent || el.value || '').replace(/\s+/g, ' ').trim();
                    if (!reBtnLabel.test(txt)) return false;
                    const rect = el.getBoundingClientRect();
                    return rect.width >= 100 && rect.height >= 30;
                  });
                  if (exactMatches.length > 0) {
                    exactMatches.sort(function(a, b) {
                      return b.getBoundingClientRect().width - a.getBoundingClientRect().width;
                    });
                    return exactMatches[0];
                  }
                  return candidates.find(function(el) {
                    const txt = (el.innerText || el.textContent || el.value || '').replace(/\s+/g, ' ').trim();
                    return reBtnLabel.test(txt);
                  }) || null;
                }

                function greenCheckDesktop(field) {
                  if (!field || !field.isConnected || !(field.value || '').trim()) return false;
                  const rect = field.getBoundingClientRect();
                  const containers = [
                    field.parentElement,
                    field.parentElement && field.parentElement.parentElement,
                    field.parentElement && field.parentElement.parentElement && field.parentElement.parentElement.parentElement
                  ].filter(Boolean);

                  for (let c = 0; c < containers.length; c++) {
                    const txt = normalizeText(containers[c].innerText || '');
                    if (
                      txt.indexOf("isn't available") !== -1 ||
                      txt.indexOf('not available') !== -1 ||
                      txt.indexOf('already') !== -1 ||
                      txt.indexOf("can't use") !== -1 ||
                      txt.indexOf('try another') !== -1
                    ) {
                      return false;
                    }
                  }

                  const reBad = /unavailable|not available|invalid|error|cross|clear|close|delete|remove/i;
                  const reGood = /available|success|checkmark|check-icon|valid|check circle/i;

                  for (let c = 0; c < containers.length; c++) {
                    const container = containers[c];
                    const icons = Array.from(container.querySelectorAll('svg, [role="img"], [aria-label], [data-testid], [title], span, i'));
                    for (let i = 0; i < icons.length; i++) {
                      const icon = icons[i];
                      if (icon === field || !desktopVisible(icon)) continue;
                      const r = icon.getBoundingClientRect();
                      if (
                        r.width < 8 || r.height < 8 ||
                        r.width > 56 || r.height > 56 ||
                        Math.abs((r.top + r.height / 2) - (rect.top + rect.height / 2)) > 28 ||
                        r.left < rect.right - 52 ||
                        r.left > rect.right + 44
                      ) continue;

                      const description = [
                        icon.getAttribute('aria-label'),
                        icon.getAttribute('data-testid'),
                        icon.getAttribute('title'),
                        icon.getAttribute('class'),
                        icon.getAttribute('color'),
                        icon.getAttribute('style')
                      ].join(' ').toLowerCase();

                      if (reBad.test(description)) continue;
                      if (reGood.test(description)) return true;

                      const svg = (icon.tagName || '').toLowerCase() === 'svg'
                        ? icon
                        : icon.querySelector('svg');
                      if (svg) {
                        const nodes = [svg].concat(Array.from(svg.querySelectorAll('*')));
                        for (let k = 0; k < nodes.length; k++) {
                          try {
                            const n = nodes[k];
                            const attrFill = n.getAttribute && n.getAttribute('fill');
                            const attrStroke = n.getAttribute && n.getAttribute('stroke');
                            const attrColor = n.getAttribute && n.getAttribute('color');
                            if (isGreenColor(attrFill) || isGreenColor(attrStroke) || isGreenColor(attrColor)) {
                              return true;
                            }
                            const cs = window.getComputedStyle(n);
                            if (isGreenColor(cs.color) || isGreenColor(cs.fill) || isGreenColor(cs.stroke)) {
                              return true;
                            }
                          } catch (_) {}
                        }
                      }
                    }
                  }
                  return false;
                }

                function selectDesktopDates(bday) {
                  const selects = Array.from(document.querySelectorAll('select')).filter(function(el) {
                    return desktopVisible(el) && !el.disabled;
                  });
                  if (selects.length >= 3) {
                    let allSelected = true;
                    const nativeSelectDesc = Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, 'value');
                    selects.forEach(function(sel, idx) {
                      const opts = Array.from(sel.options || []);
                      const inf = getInputInfoStr(sel);
                      const hasYear = inf.indexOf('year') !== -1 || opts.some(function(o) { return /^(19\d\d|20\d\d)$/.test((o.value || o.text || '').trim()); });
                      const hasMonth = inf.indexOf('month') !== -1 || opts.some(function(o) { return /january|february|jan|feb/i.test((o.text || '').trim()); });
                      let targetOpt = null;
                      if (hasYear || (!hasMonth && idx === 2)) {
                        targetOpt = opts.find(function(o) {
                          return (o.value || '').trim() === String(bday.yyyy) || (o.text || '').trim() === String(bday.yyyy);
                        });
                      } else if (hasMonth || idx === 0) {
                        targetOpt = matchSelectMonthOption(opts, bday);
                      } else {
                        targetOpt = opts.find(function(o) {
                          const v = (o.value || '').trim();
                          const t = (o.text || '').trim();
                          return v === String(bday.ddNum) || v === bday.dd || t === String(bday.ddNum) || t === bday.dd;
                        });
                      }
                      if (targetOpt && sel.value !== targetOpt.value) {
                        try {
                          if (sel._valueTracker) sel._valueTracker.setValue('');
                          if (nativeSelectDesc && nativeSelectDesc.set) nativeSelectDesc.set.call(sel, targetOpt.value);
                          else sel.value = targetOpt.value;
                          sel.dispatchEvent(new Event('input', { bubbles: true }));
                          sel.dispatchEvent(new Event('change', { bubbles: true }));
                        } catch (_) {}
                      }
                      if (!sel.value || /^(month|day|year)$/i.test(sel.value.trim())) {
                        allSelected = false;
                      }
                    });
                    return allSelected ? 'done' : 'pending';
                  }

                  const customTriggers = Array.from(document.querySelectorAll(
                    'button, [role="button"], [role="combobox"], [aria-haspopup="listbox"]'
                  )).filter(desktopVisible);
                  const monthTarget = MONTH_NAMES_FULL[bday.mmNum - 1];
                  const specs = [
                    { label: 'month', value: monthTarget, shortVal: MONTH_NAMES_SHORT[bday.mmNum - 1], numVal: String(bday.mmNum) },
                    { label: 'day', value: String(bday.ddNum), shortVal: bday.dd, numVal: String(bday.ddNum) },
                    { label: 'year', value: String(bday.yyyy), shortVal: String(bday.yyyy), numVal: String(bday.yyyy) }
                  ];
                  let anyUnselected = false;
                  for (let i = 0; i < specs.length; i++) {
                    const spec = specs[i];
                    const trig = customTriggers.find(function(b) {
                      const txt = normalizeText(b.innerText || b.textContent || '');
                      const aria = normalizeText(b.getAttribute('aria-label') || '');
                      return txt === spec.label || (!txt && aria === spec.label);
                    });
                    if (trig) {
                      anyUnselected = true;
                      if (!desktopDateInFlight) {
                        desktopDateInFlight = true;
                        performRealClick(trig);
                        let tries = 0;
                        function pickCustomOption() {
                          if (!window.__blastAutoSignupEnabled) {
                            desktopDateInFlight = false;
                            return;
                          }
                          const opts = Array.from(document.querySelectorAll(
                            '[role="option"], [role="menuitem"], [role="menuitemradio"], [role="radio"], [role="listbox"] [role="button"], [role="listitem"], li'
                          )).filter(desktopVisible);
                          const match = opts.find(function(o) {
                            const txt = normalizeText(o.innerText || o.textContent || '');
                            return txt === spec.value || txt === spec.shortVal || (spec.label === 'month' && txt === spec.numVal);
                          });
                          if (match) {
                            try { match.scrollIntoView({ block: 'nearest' }); } catch (_) {}
                            performRealClick(match);
                            desktopDateInFlight = false;
                            setTimeout(function() {
                              if (typeof window.__blastRunAutoStep === 'function') window.__blastRunAutoStep();
                            }, 120);
                            return;
                          }
                          tries++;
                          if (tries < 15) {
                            setTimeout(pickCustomOption, 60);
                          } else {
                            desktopDateInFlight = false;
                          }
                        }
                        setTimeout(pickCustomOption, 70);
                      }
                      break;
                    }
                  }
                  return anyUnselected ? 'pending' : 'done';
                }

                function handleDesktopSinglePageSignup(fullBodyLower) {
                  const desktopMode = Boolean(window.__blastDesktopMode);
                  const list = desktopMode ? getDesktopInputs() : getVisibleInputs();
                  const pField = list.find(function(el) { return (el.type || '').toLowerCase() === 'password'; });
                  if (!pField) return false;

                  const nonPwd = list.filter(function(el) { return el !== pField; });
                  if (nonPwd.length < 2) return false;

                  const eField = nonPwd.find(function(el) {
                    const inf = getInputInfoStr(el);
                    return inf.indexOf('mobile number or email') !== -1 || inf.indexOf('email') !== -1 || inf.indexOf('e-mail') !== -1;
                  }) || (desktopMode ? nonPwd[0] : null);

                  const uField = nonPwd.slice().reverse().find(function(el) {
                    if (el === eField) return false;
                    return getInputInfoStr(el).indexOf('username') !== -1;
                  }) || (desktopMode ? nonPwd[nonPwd.length - 1] : null);

                  if (!eField || !uField || eField === uField) return false;

                  const nField = nonPwd.find(function(el) {
                    if (el === eField || el === uField) return false;
                    const inf = getInputInfoStr(el);
                    return inf.indexOf('full name') !== -1 || inf.indexOf('full_name') !== -1 || inf.indexOf('fullname') !== -1 || /\bname\b/.test(inf);
                  }) || (desktopMode ? nonPwd.find(function(el) { return el !== eField && el !== uField; }) : null);

                  if (desktopSignupSubmittedAt > 0 && (Date.now() - desktopSignupSubmittedAt) < 8000) {
                    return true;
                  }

                  const bridge = readAutoBridgeState();
                  if (!bridge.autoEnabled || !bridge.igEmail || !bridge.igUser) {
                    return true;
                  }

                  const targetEmail = bridge.igEmail.trim();
                  const targetUser = bridge.igUser.trim();
                  if (!targetEmail || !targetUser) return true;

                  if (!desktopPwd) desktopPwd = pickRandom6DigitPassword();
                  if (!desktopFullName) desktopFullName = pickRandomBdName();
                  if (!desktopBday) desktopBday = pickRandomBirthday25To40();

                  if ((eField.value || '').trim() !== targetEmail) {
                    fastFillDesktop(eField, targetEmail);
                  }
                  if ((pField.value || '') !== desktopPwd) {
                    fastFillDesktop(pField, desktopPwd);
                  }
                  if (nField && !(nField.value || '').trim()) {
                    fastFillDesktop(nField, desktopFullName);
                  }
                  const dateStatus = selectDesktopDates(desktopBday);
                  if ((uField.value || '').trim() !== targetUser) {
                    fastFillDesktop(uField, targetUser);
                    try { uField.dispatchEvent(new Event('blur', { bubbles: true })); } catch (_) {}
                  }

                  const eOk = (eField.value || '').trim() === targetEmail;
                  const pOk = (pField.value || '').length >= 6;
                  const nOk = !nField || (nField.value || '').trim().length > 0;
                  const uOk = (uField.value || '').trim() === targetUser;
                  const bdayOk = dateStatus === 'done';
                  const uValid = greenCheckDesktop(uField);

                  if (eOk && pOk && nOk && uOk && bdayOk && uValid && canRunStep('desktop_signup_submit', 2200)) {
                    const submitBtn = findDesktopSubmitButton();
                    if (submitBtn && isEnabledDesktop(submitBtn)) {
                      setTimeout(function() {
                        if (!window.__blastAutoSignupEnabled) return;
                        const btnAgain = findDesktopSubmitButton();
                        if (btnAgain && isEnabledDesktop(btnAgain)) {
                          desktopSignupSubmittedAt = Date.now();
                          performRealClick(btnAgain);
                        }
                      }, 400);
                    }
                  }
                  return true;
                }

                function checkChainOutcomes(fullBodyLower) {
                  const bridge = readAutoBridgeState();
                  if (!bridge.autoEnabled || (!bridge.igEmail && !bridge.igUser)) return false;

                  if (/confirm you['’]?re human|continue you['’]?re human|you['’]?re human|help us confirm|confirm your identity|confirm you['’]?re not a robot|captcha|security check|suspended your account|account has been disabled|we restrict certain activity|protect our community|let us know if you think|please wait a few minutes before you try again|confirmation code you entered is invalid or has expired/i.test(fullBodyLower)) {
                    if (!errorReported && canRunStep('bridge_human_err', 5000)) {
                      errorReported = true;
                      setTimeout(function() {
                        try {
                          if (window.BlastAutoBridge && typeof window.BlastAutoBridge.onHumanVerificationOrError === 'function') {
                            window.BlastAutoBridge.onHumanVerificationOrError('Human verification or restriction detected');
                          }
                        } catch (_) {}
                      }, 1500);
                    }
                    return true;
                  }

                  const path = (location.pathname || '').toLowerCase();
                  const isAuthPath = path.indexOf('/accounts/login') !== -1 ||
                    path.indexOf('/accounts/emailsignup') !== -1 ||
                    path.indexOf('/accounts/signup') !== -1 ||
                    path.indexOf('/challenge') !== -1;

                  const visibleInputsNow = window.__blastDesktopMode ? getDesktopInputs() : getVisibleInputs();
                  const visiblePwd = visibleInputsNow.some(function(el) { return (el.type || '').toLowerCase() === 'password'; });
                  const visibleUser = visibleInputsNow.some(function(el) { return getInputInfoStr(el).indexOf('username') !== -1; });
                  const visibleOtp = !!(window.__blastDesktopMode ? findDesktopOtpInput() : findOtpInputStrict());
                  const isSignupOrAuthDom = visibleInputsNow.length > 0 || visiblePwd || visibleUser || visibleOtp ||
                    fullBodyLower.indexOf('get started on instagram') !== -1 ||
                    fullBodyLower.indexOf('already have an account') !== -1 ||
                    fullBodyLower.indexOf('create an account') !== -1 ||
                    fullBodyLower.indexOf('sign up') !== -1 ||
                    fullBodyLower.indexOf('log in') !== -1 ||
                    fullBodyLower.indexOf('enter the confirmation code') !== -1 ||
                    fullBodyLower.indexOf('enter confirmation code') !== -1 ||
                    fullBodyLower.indexOf('confirmation code') !== -1;

                  const hasNav = !!document.querySelector('nav, svg[aria-label="Home"], a[href="/"], [role="navigation"]');
                  const hasSaveLoginPrompt = fullBodyLower.indexOf('save your login info') !== -1;
                  const isLoggedInPath = path.indexOf('/direct') !== -1 || path.indexOf('/explore') !== -1;

                  if (!isAuthPath && !isSignupOrAuthDom && (hasNav || hasSaveLoginPrompt || isLoggedInPath)) {
                    if (canRunStep('bridge_cookie_check', 1800)) {
                      try {
                        if (window.BlastAutoBridge && typeof window.BlastAutoBridge.onSignupCompletedCandidate === 'function') {
                          window.BlastAutoBridge.onSignupCompletedCandidate();
                        }
                      } catch (_) {}
                    }
                    return true;
                  }
                  return false;
                }

                // Subtle Human Touch Engine: rare inert blank-area taps & light up/down micro-swipes while waiting
                const INTERACTIVE_SELECTOR = 'button, a, input, select, textarea, label, [role="button"], [role="link"], [role="textbox"], [role="checkbox"], [role="switch"], [role="menuitem"], [tabindex], [contenteditable], svg';
                let lastUserInteractionAt = 0;
                let lastIdleGestureAt = Date.now();
                let nextIdleCooldownMs = 9000 + Math.floor(Math.random() * 5500);
                let gestureInFlight = false;
                let gestureToken = 0;
                let currentScreenGestureKey = '';
                let gesturesOnCurrentScreen = 0;

                const markUserInteraction = function(e) {
                  if (!e || e.isTrusted !== true) return;
                  lastUserInteractionAt = Date.now();
                  gestureToken++;
                };
                document.addEventListener('touchstart', markUserInteraction, { passive: true, capture: true });
                document.addEventListener('keydown', markUserInteraction, { passive: true, capture: true });
                document.addEventListener('input', markUserInteraction, { passive: true, capture: true });
                document.addEventListener('paste', markUserInteraction, { passive: true, capture: true });

                function collectInteractiveRects() {
                  const nodes = document.querySelectorAll(INTERACTIVE_SELECTOR);
                  const rects = [];
                  for (let i = 0; i < nodes.length; i++) {
                    const n = nodes[i];
                    if (!isVisible(n)) continue;
                    const r = n.getBoundingClientRect();
                    if (r.width >= 4 && r.height >= 4) rects.push(r);
                  }
                  return rects;
                }

                function isPointClearOfInteractive(x, y, interactiveRects, marginPx) {
                  for (let i = 0; i < interactiveRects.length; i++) {
                    const r = interactiveRects[i];
                    if (x >= r.left - marginPx && x <= r.right + marginPx &&
                        y >= r.top - marginPx && y <= r.bottom + marginPx) {
                      return false;
                    }
                  }
                  return true;
                }

                function findSafeBlankSpot(forSwipe) {
                  const vw = window.innerWidth || document.documentElement.clientWidth || 390;
                  const vh = window.innerHeight || document.documentElement.clientHeight || 800;
                  const interactiveRects = collectInteractiveRects();
                  const candidates = [];
                  if (forSwipe) {
                    candidates.push(
                      [Math.round(vw * 0.14), Math.round(vh * 0.44)],
                      [Math.round(vw * 0.86), Math.round(vh * 0.48)],
                      [Math.round(vw * 0.25), Math.round(vh * 0.72)],
                      [Math.round(vw * 0.74), Math.round(vh * 0.74)],
                      [Math.round(vw * 0.50), Math.round(vh * 0.82)]
                    );
                  } else {
                    candidates.push(
                      [Math.round(vw * 0.12), Math.round(vh * 0.16)],
                      [Math.round(vw * 0.88), Math.round(vh * 0.18)],
                      [Math.round(vw * 0.10), Math.round(vh * 0.52)],
                      [Math.round(vw * 0.90), Math.round(vh * 0.54)],
                      [Math.round(vw * 0.22), Math.round(vh * 0.78)],
                      [Math.round(vw * 0.78), Math.round(vh * 0.82)],
                      [Math.round(vw * 0.50), Math.round(vh * 0.86)]
                    );
                  }

                  for (let i = 0; i < candidates.length; i++) {
                    const jx = Math.round((Math.random() - 0.5) * 14);
                    const jy = Math.round((Math.random() - 0.5) * 14);
                    const x = Math.max(12, Math.min(vw - 12, candidates[i][0] + jx));
                    const y = Math.max(64, Math.min(vh - 28, candidates[i][1] + jy));
                    if (!isPointClearOfInteractive(x, y, interactiveRects, 26)) continue;
                    const hit = document.elementFromPoint(x, y);
                    if (!hit) continue;
                    if (hit.closest && hit.closest(INTERACTIVE_SELECTOR)) continue;
                    try {
                      if (window.getComputedStyle(hit).cursor === 'pointer') continue;
                    } catch (_) {}
                    return { target: hit, x: x, y: y };
                  }
                  return null;
                }

                function canSafelyMicroSwipe() {
                  const vh = window.innerHeight || document.documentElement.clientHeight || 800;
                  const important = Array.from(document.querySelectorAll('input, button, [role="button"]')).filter(isVisible);
                  for (let i = 0; i < important.length; i++) {
                    const r = important[i].getBoundingClientRect();
                    if (r.top < 46 || r.bottom > vh - 46) {
                      return false;
                    }
                  }
                  return true;
                }

                function dispatchInertPointer(target, type, x, y) {
                  try {
                    target.dispatchEvent(new PointerEvent(type, {
                      bubbles: true,
                      cancelable: true,
                      view: window,
                      clientX: x,
                      clientY: y,
                      pointerId: 1,
                      pointerType: 'touch',
                      isPrimary: true
                    }));
                  } catch (_) {}
                }

                function performSafeBlankTap() {
                  const spot = findSafeBlankSpot(false);
                  if (!spot) return false;
                  const myToken = ++gestureToken;
                  gestureInFlight = true;
                  const prevActive = document.activeElement;
                  dispatchInertPointer(spot.target, 'pointerdown', spot.x, spot.y);
                  dispatchSafeTouch(spot.target, 'touchstart', spot.x, spot.y);
                  const holdMs = 45 + Math.floor(Math.random() * 48);
                  setTimeout(function() {
                    dispatchInertPointer(spot.target, 'pointerup', spot.x, spot.y);
                    dispatchSafeTouch(spot.target, 'touchend', spot.x, spot.y);
                    gestureInFlight = false;
                    if (myToken === gestureToken && prevActive && prevActive.tagName === 'INPUT' &&
                        document.body && document.body.contains(prevActive) && document.activeElement !== prevActive) {
                      try { prevActive.focus({ preventScroll: true }); } catch (_) {}
                    }
                  }, holdMs);
                  return true;
                }

                function performSubtleMicroSwipe() {
                  if (!canSafelyMicroSwipe()) return false;
                  const spot = findSafeBlankSpot(true);
                  if (!spot) return false;
                  const myToken = ++gestureToken;
                  gestureInFlight = true;
                  const prevActive = document.activeElement;
                  const vh = window.innerHeight || document.documentElement.clientHeight || 800;
                  const docEl = document.scrollingElement || document.documentElement;
                  const scrollable = docEl && (docEl.scrollHeight > vh + 24);
                  const downDist = 16 + Math.floor(Math.random() * 14);
                  const upDist = Math.max(12, downDist - (2 + Math.floor(Math.random() * 6)));
                  let curY = spot.y;

                  dispatchInertPointer(spot.target, 'pointerdown', spot.x, curY);
                  dispatchSafeTouch(spot.target, 'touchstart', spot.x, curY);

                  let stepIdx = 0;
                  const downSteps = 4;
                  const upSteps = 3;

                  function runDownStep() {
                    if (myToken !== gestureToken || !window.__blastAutoSignupEnabled || (Date.now() - lastUserInteractionAt) < 2500) {
                      dispatchInertPointer(spot.target, 'pointerup', spot.x, curY);
                      dispatchSafeTouch(spot.target, 'touchend', spot.x, curY);
                      gestureInFlight = false;
                      return;
                    }
                    if (stepIdx < downSteps) {
                      const dy = Math.round(downDist / downSteps);
                      curY = Math.max(40, curY - dy);
                      dispatchInertPointer(spot.target, 'pointermove', spot.x, curY);
                      dispatchSafeTouch(spot.target, 'touchmove', spot.x, curY);
                      if (scrollable) {
                        try { window.scrollBy(0, dy); } catch (_) {}
                      }
                      stepIdx++;
                      setTimeout(runDownStep, 26 + Math.floor(Math.random() * 14));
                    } else {
                      stepIdx = 0;
                      setTimeout(runUpStep, 170 + Math.floor(Math.random() * 110));
                    }
                  }

                  function runUpStep() {
                    if (myToken !== gestureToken || !window.__blastAutoSignupEnabled || (Date.now() - lastUserInteractionAt) < 2500) {
                      dispatchInertPointer(spot.target, 'pointerup', spot.x, curY);
                      dispatchSafeTouch(spot.target, 'touchend', spot.x, curY);
                      gestureInFlight = false;
                      return;
                    }
                    if (stepIdx < upSteps) {
                      const dy = Math.round(upDist / upSteps);
                      curY = Math.min(vh - 20, curY + dy);
                      dispatchInertPointer(spot.target, 'pointermove', spot.x, curY);
                      dispatchSafeTouch(spot.target, 'touchmove', spot.x, curY);
                      if (scrollable) {
                        try { window.scrollBy(0, -dy); } catch (_) {}
                      }
                      stepIdx++;
                      setTimeout(runUpStep, 28 + Math.floor(Math.random() * 14));
                    } else {
                      dispatchInertPointer(spot.target, 'pointerup', spot.x, curY);
                      dispatchSafeTouch(spot.target, 'touchend', spot.x, curY);
                      gestureInFlight = false;
                      if (prevActive && prevActive.tagName === 'INPUT' &&
                          document.body && document.body.contains(prevActive) && document.activeElement !== prevActive) {
                        try { prevActive.focus({ preventScroll: true }); } catch (_) {}
                      }
                    }
                  }

                  setTimeout(runDownStep, 24);
                  return true;
                }

                function maybeRunSubtleHumanGesture(pageText) {
                  if (!window.__blastAutoSignupEnabled) return;
                  if (gestureInFlight || activeClickInFlight || usernamePollInFlight || agreeFirstReadyAt > 0) return;
                  const now = Date.now();
                  if ((now - lastUserInteractionAt) < 3500) return;
                  if ((now - lastIdleGestureAt) < nextIdleCooldownMs) return;

                  const screenKey = (location.pathname || '') + ':' + (pageText || '').slice(0, 56);
                  if (currentScreenGestureKey !== screenKey) {
                    currentScreenGestureKey = screenKey;
                    gesturesOnCurrentScreen = 0;
                    return;
                  }
                  if (gesturesOnCurrentScreen >= 2) return;

                  const performed = (Math.random() < 0.55) ? performSafeBlankTap() : performSubtleMicroSwipe();
                  if (performed) {
                    lastIdleGestureAt = now;
                    nextIdleCooldownMs = 9500 + Math.floor(Math.random() * 6500);
                    gesturesOnCurrentScreen++;
                  }
                }

                function runStep() {
                  if (!window.__blastAutoSignupEnabled) return;
                  if (location.hostname.toLowerCase().indexOf('instagram.com') === -1) return;

                  const fullBodyLower = normalizeText(document.body ? document.body.innerText : '');
                  if (!fullBodyLower) return;
                  if (checkChainOutcomes(fullBodyLower)) return;

                  if (window.__blastDesktopMode) {
                    if (handleCodeScreen(fullBodyLower, fullBodyLower)) {
                      maybeRunSubtleHumanGesture(fullBodyLower);
                      return;
                    }
                    if (handleDesktopSinglePageSignup(fullBodyLower)) {
                      maybeRunSubtleHumanGesture(fullBodyLower);
                      return;
                    }
                  }

                  const pageText = detectActiveScreenText() || fullBodyLower;
                  if (!pageText) return;

                  let screenHandled = false;
                  if (handleAgreeScreen(pageText, fullBodyLower)) screenHandled = true;
                  else if (handleCodeScreen(pageText, fullBodyLower)) screenHandled = true;
                  else if (handleDesktopSinglePageSignup(fullBodyLower)) screenHandled = true;
                  else if (handleUsernameScreen(pageText)) screenHandled = true;
                  else if (handleNameScreen(pageText)) screenHandled = true;
                  else if (handleBirthdayScreen(pageText)) screenHandled = true;
                  else if (handlePasswordScreen(pageText)) screenHandled = true;
                  else if (handleEmailScreen(pageText)) screenHandled = true;
                  else if (handleMobileScreen(pageText)) screenHandled = true;

                  if (screenHandled) {
                    maybeRunSubtleHumanGesture(pageText);
                  }
                }

                try {
                  Object.defineProperty(window, '__blastRunAutoStep', {
                    value: runStep,
                    writable: true,
                    enumerable: false,
                    configurable: true
                  });
                } catch (_) {
                  window.__blastRunAutoStep = runStep;
                }

                let debounceTimer = null;
                const scheduleRun = function() {
                  gestureToken++;
                  if (!window.__blastAutoSignupEnabled) return;
                  if (debounceTimer) clearTimeout(debounceTimer);
                  debounceTimer = setTimeout(runStep, 180);
                };

                function attachObserver() {
                  const target = document.body || document.documentElement;
                  if (target && !observerAttached) {
                    observerAttached = true;
                    const observer = new MutationObserver(scheduleRun);
                    observer.observe(target, { childList: true, subtree: true });
                  }
                }
                attachObserver();
                if (!document.body) {
                  document.addEventListener('DOMContentLoaded', attachObserver);
                }

                setInterval(function() {
                  attachObserver();
                  if (window.__blastAutoSignupEnabled) {
                    runStep();
                  }
                }, 600);

                if (window.__blastAutoSignupEnabled) {
                  runStep();
                }
              } catch (_) {}
            })();
        """.trimIndent()
    }
}
