package com.example.browser

object TelegramAutomationScript {

    fun buildInstallScript(initialStateJson: String): String {
        val escapedJson = initialStateJson
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "")

        return """
            (function() {
              try {
                if (typeof window.__tgRunToken !== 'number') {
                  window.__tgRunToken = 0;
                }
                if (typeof window.__tgBusy !== 'boolean') {
                  window.__tgBusy = false;
                }
                if (typeof window.__tgLastCycleId !== 'number') {
                  window.__tgLastCycleId = -1;
                }

                window.__tgSyncBridgeState = function(rawJson) {
                  try {
                    const parsed = typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson;
                    window.__tgBridgeState = parsed || { autoEnabled: false, phase: 'IDLE', cycleId: 0 };
                    window.__tgAutoEnabled = !!window.__tgBridgeState.autoEnabled;
                    if (!window.__tgAutoEnabled) {
                      window.__tgRunToken++;
                      window.__tgBusy = false;
                    } else {
                      const cid = typeof window.__tgBridgeState.cycleId === 'number' ? window.__tgBridgeState.cycleId : 0;
                      if (window.__tgBridgeState.phase === 'RUNNING_TASKL1' && cid !== window.__tgLastCycleId) {
                        window.__tgRunToken++;
                        window.__tgBusy = false;
                      }
                      if (typeof window.__tgCheckAndDispatch === 'function') {
                        window.__tgCheckAndDispatch();
                      }
                    }
                  } catch (_) {}
                };

                window.__tgSyncBridgeState('$escapedJson');

                if (window.__tgVaultAutomationInstalled) {
                  return;
                }
                window.__tgVaultAutomationInstalled = true;

                const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

                function readBridgeState() {
                  try {
                    if (window.AndroidTgBridge && typeof window.AndroidTgBridge.getStateJson === 'function') {
                      const raw = window.AndroidTgBridge.getStateJson();
                      if (raw) {
                        window.__tgBridgeState = JSON.parse(raw);
                        window.__tgAutoEnabled = !!window.__tgBridgeState.autoEnabled;
                      }
                    }
                  } catch (_) {}
                  return window.__tgBridgeState || { autoEnabled: false, phase: 'IDLE' };
                }

                function logTg(msg, level) {
                  try {
                    if (window.AndroidTgBridge && typeof window.AndroidTgBridge.logEvent === 'function') {
                      window.AndroidTgBridge.logEvent(String(msg), String(level || 'INFO'));
                    }
                  } catch (_) {}
                }

                function isAutoActive(myToken) {
                  const st = readBridgeState();
                  if (!st.autoEnabled) return false;
                  if (typeof myToken === 'number' && myToken !== window.__tgRunToken) return false;
                  return true;
                }

                function isRealTelegramButton(el) {
                  if (!el || !el.isConnected || !el.getClientRects().length) return false;
                  if (el.closest('.is-out')) return false;
                  if (
                    el.closest('.chat-input-control') ||
                    el.classList.contains('chat-input-control-button') ||
                    el.closest('.bot-commands, .btn-menu, .menu-wrapper, .autocomplete-helper, .topbar, .sidebar-left')
                  ) {
                    return false;
                  }
                  if (document.querySelector('.chat.active') && el.closest('.chat') && !el.closest('.chat.active')) {
                    return false;
                  }
                  const style = getComputedStyle(el);
                  if (
                    style.display === 'none' ||
                    style.visibility === 'hidden' ||
                    style.pointerEvents === 'none' ||
                    parseFloat(style.opacity) === 0
                  ) {
                    return false;
                  }
                  const rect = el.getBoundingClientRect();
                  if (rect.width <= 0 || rect.height <= 0) return false;
                  if (rect.right <= 0 || rect.left >= window.innerWidth) return false;

                  const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                  if (text.startsWith('/')) return false;

                  return !!(
                    el.classList.contains('reply-markup-button') ||
                    el.closest('.reply-markup') ||
                    el.closest('.reply-keyboard') ||
                    el.closest('.InlineButtons') ||
                    el.closest('.ReplyKeyboard')
                  );
                }

                function isRealTelegramButtonF2(el) {
                  if (!el || !el.isConnected || !el.getClientRects().length) return false;
                  if (el.closest('.is-out')) return false;
                  return !!(
                    el.classList.contains('reply-markup-button') ||
                    el.closest('.reply-markup') ||
                    el.closest('.reply-keyboard') ||
                    el.tagName.toLowerCase() === 'button'
                  );
                }

                function getChatSnapshotCount() {
                  const bubbles = document.querySelectorAll('.bubble, .message, [data-mid]');
                  const chatContainer = document.querySelector('.bubbles-inner, .messages-container, .chat-history, [class*="bubbles"]');
                  const chatTextLen = (chatContainer ? chatContainer.innerText : document.body.innerText || '').length;
                  return bubbles.length + ':' + chatTextLen;
                }

                function getChatAreaText() {
                  const bubbles = [...document.querySelectorAll('.bubble, .message, [data-mid]')];
                  if (bubbles.length > 0) {
                    return bubbles.map(b => b.innerText || b.textContent || '').join('\n');
                  }
                  const chatContainer = document.querySelector('.bubbles-inner, .messages-container, .chat-history, [class*="bubbles"]');
                  return (chatContainer ? chatContainer.innerText : document.body.innerText) || '';
                }

                function extractSixDigitCodesFromText(text) {
                  if (!text) return [];
                  const reOtp = /(?:^|[^0-9])([0-9]{6})(?=$|[^0-9])/g;
                  return [...text.matchAll(reOtp)].map(m => m[1].trim());
                }

                async function waitForMessageDelivery(timeoutMs, myToken) {
                  const startTime = Date.now();
                  while (Date.now() - startTime < timeoutMs) {
                    if (!isAutoActive(myToken)) return false;
                    const outBubbles = document.querySelectorAll('.bubble.is-out, .message.is-out, [class*="is-out"]');
                    if (outBubbles.length > 0) {
                      const latestBubble = outBubbles[outBubbles.length - 1];
                      const text = latestBubble.innerText || latestBubble.textContent || '';
                      if (text.includes('/start') || text.includes('ZCWW') || text.length < 50) {
                        const hasClock = latestBubble.querySelector('.icon-message-clock, [class*="clock"], [class*="pending"]');
                        const hasCheck = latestBubble.querySelector('.icon-message-check, [class*="check"], [class*="status"]');
                        if (hasCheck || !hasClock) {
                          await sleep(300);
                          return true;
                        }
                      }
                    }
                    await sleep(300);
                  }
                  return true;
                }

                function getActiveIncomingBubbles() {
                  const scope = document.querySelector('.chat.active') || document;
                  return [...scope.querySelectorAll('.bubble:not(.is-out)')].filter(b => b.isConnected);
                }

                function isInRecentBubblesOrKeyboard(el, bubbleCount = 3) {
                  if (!el) return false;
                  if (el.closest('.reply-keyboard, .ReplyKeyboard')) return true;
                  const incoming = getActiveIncomingBubbles();
                  if (incoming.length === 0) return !el.closest('.bubble.is-out');
                  const recent = incoming.slice(-bubbleCount);
                  return recent.some(b => b.contains(el));
                }

                function findTasksButton() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 4)) return false;
                    const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    return /tasks/i.test(text);
                  });
                  matches.sort((a, b) =>
                    (a.getBoundingClientRect().width * a.getBoundingClientRect().height) -
                    (b.getBoundingClientRect().width * b.getBoundingClientRect().height)
                  );
                  return matches[0] || null;
                }

                function findCancelButton() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 2)) return false;
                    const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    return /cancel/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function findReturnToMainMenuButton() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 3)) return false;
                    const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    return /return to main menu|main menu|menu/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                let lastKbToggleAt = 0;
                function ensureReplyKeyboardVisibleIfCollapsed() {
                  const now = Date.now();
                  if (now - lastKbToggleAt < 4000) return;
                  const scope = document.querySelector('.chat.active') || document;
                  const rk = scope.querySelector('.reply-keyboard, .ReplyKeyboard');
                  const rkVisible = rk && rk.isConnected && rk.getClientRects().length > 0 && rk.getBoundingClientRect().height > 12;
                  if (rkVisible) return;

                  const toggleSelectors = [
                    '.chat.active .chat-input button.toggle-reply-markup',
                    '.chat.active .chat-input button[class*="botkeyboard"]',
                    '.chat.active .chat-input .tgico-botkeyboard',
                    '.chat-input button.toggle-reply-markup',
                    '.chat-input button[class*="botkeyboard"]'
                  ];
                  for (const sel of toggleSelectors) {
                    const btn = document.querySelector(sel);
                    if (btn && btn.isConnected && btn.getClientRects().length > 0) {
                      lastKbToggleAt = now;
                      dispatchFullTap(btn.closest('button') || btn);
                      return;
                    }
                  }
                }

                function findTaskOrHandleCancel() {
                  const taskBtn = findTasksButton();
                  if (taskBtn) return taskBtn;

                  const returnMenuBtn = findReturnToMainMenuButton();
                  if (returnMenuBtn) {
                    if (!returnMenuBtn._clicked) {
                      returnMenuBtn._clicked = true;
                      logTg('Clicking Return to main menu...', 'WARN');
                      dispatchFullTap(returnMenuBtn);
                      setTimeout(() => { delete returnMenuBtn._clicked; }, 3000);
                    }
                    return null;
                  }

                  ensureReplyKeyboardVisibleIfCollapsed();

                  const cancelBtn = findCancelButton();
                  if (cancelBtn) {
                    if (!cancelBtn._clicked) {
                      cancelBtn._clicked = true;
                      logTg('Tasks not found, clicking Cancel...', 'WARN');
                      dispatchFullTap(cancelBtn);
                      setTimeout(() => { delete cancelBtn._clicked; }, 3000);
                    }
                    return null;
                  }
                  return null;
                }

                function findCookiesButtonPayGo() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 2)) return false;
                    const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    return /cookies/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function findCreateInstButtonPayGo() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 3)) return false;
                    const text = (el.innerText || el.textContent || '').trim();
                    return /Create Inst \(2FA\)/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function findDynamicAmountButton() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 3)) return false;
                    const text = (el.innerText || el.textContent || '').trim();
                    if (/2fa|create\s*inst/i.test(text)) return false;
                    return /\(\s*\$\s*0\.0\d+\s*\)/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function findDynamicCreateInstButtonTaskL1() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 3)) return false;
                    const text = (el.innerText || el.textContent || '').trim();
                    if (/2fa/i.test(text)) return false;
                    return (/Create Inst/i.test(text) && /\$\s*0\.0\d+/i.test(text)) || /^Create Inst/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function findFinalStartButton() {
                  const inlineElements = document.querySelectorAll(
                    '.bubble:not(.is-out) .reply-markup .reply-markup-button, .reply-markup .reply-markup-button, .reply-markup button, .reply-markup div[role="button"], .InlineButtons button'
                  );
                  const fallbackElements = document.querySelectorAll(
                    '.reply-keyboard .reply-markup-button, .reply-markup-button, .reply-keyboard button, .reply-keyboard div[role="button"], .ReplyKeyboard button'
                  );

                  const filterStartButtons = list => [...new Set(list)].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 3)) return false;
                    const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    if (!text || text.startsWith('/') || /\/start/i.test(text)) return false;
                    return text === 'Start' || /^Start$/i.test(text) || /^(?!\/)\S*\s*Start$/i.test(text);
                  });

                  let matches = filterStartButtons(inlineElements);
                  if (matches.length === 0) {
                    matches = filterStartButtons(fallbackElements);
                  }
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function findGetCodeButton() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButton(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 3)) return false;
                    const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    return /Get\s*code/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function getAllEmailsOnScreen() {
                  const reEmail = /Email:\s*([a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,})/gi;
                  const bodyText = getChatAreaText() + '\n' + (document.body.innerText || '');
                  return [...bodyText.matchAll(reEmail)].map(m => m[1].trim());
                }

                function getAllLoginsOnScreen() {
                  const reLogin = /Login:\s*([^\s\n]+)/gi;
                  const bodyText = getChatAreaText() + '\n' + (document.body.innerText || '');
                  return [...bodyText.matchAll(reLogin)].map(m => m[1].trim());
                }

                async function executeStepWithVerify(stepName, findBtnFn, isConfirmedFn, fastPoll, myToken) {
                  logTg('Searching: ' + stepName);
                  const pollDelay = fastPoll ? 80 : 400;
                  const maxSearch = fastPoll ? 150 : 180;
                  const isFinalStartStep = /Final Start button/i.test(stepName);

                  let btn = null;
                  for (let i = 0; i < maxSearch; i++) {
                    if (!isAutoActive(myToken)) return false;
                    btn = findBtnFn();
                    if (btn) break;
                    await sleep(pollDelay);
                  }

                  if (!btn) {
                    logTg(stepName + ' not found.', 'ERROR');
                    return false;
                  }

                  if (isFinalStartStep) await sleep(400);
                  let startButtonClicked = false;

                  for (let attempt = 1; attempt <= 30; attempt++) {
                    if (!isAutoActive(myToken)) return false;
                    btn = findBtnFn();

                    if (!btn) {
                      if (isConfirmedFn()) {
                        logTg(stepName + ' confirmed!', 'SUCCESS');
                        return true;
                      }
                      await sleep(900);
                      continue;
                    }

                    const beforeSnap = getChatSnapshotCount();
                    const clickTarget = btn.closest('button, .reply-markup-button') || btn;
                    if (isFinalStartStep) startButtonClicked = true;
                    clickTarget.click();

                    await waitForMessageDelivery(5000, myToken);
                    if (!isAutoActive(myToken)) return false;

                    const waitChecks = isFinalStartStep ? 15 : 20;
                    for (let w = 0; w < waitChecks; w++) {
                      await sleep(250);
                      if (!isAutoActive(myToken)) return false;
                      if (isConfirmedFn()) {
                        logTg(stepName + ' confirmed!', 'SUCCESS');
                        return true;
                      }
                    }

                    const afterSnap = getChatSnapshotCount();
                    if (afterSnap !== beforeSnap && isConfirmedFn()) {
                      return true;
                    }
                  }
                  return false;
                }

                function getActiveChatTitleText() {
                  const selectors = [
                    '.chat.active .topbar .peer-title',
                    '.chat.active .chat-info .peer-title',
                    '.topbar .chat-info .peer-title',
                    '.chat-info .peer-title',
                    '.topbar .peer-title'
                  ];
                  for (const sel of selectors) {
                    const els = document.querySelectorAll(sel);
                    for (const el of els) {
                      if (!el.isConnected || !el.getClientRects().length) continue;
                      const rect = el.getBoundingClientRect();
                      if (rect.width > 0 && rect.height > 0 && rect.right > 0 && rect.left < window.innerWidth) {
                        const txt = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                        if (txt) return txt.toLowerCase();
                      }
                    }
                  }
                  return '';
                }

                function isActiveChatMatching(matchTerms) {
                  const activeTitle = getActiveChatTitleText();
                  if (!activeTitle) return false;
                  return matchTerms.some(t => activeTitle.includes(t.toLowerCase()));
                }

                function findVisibleMobileBackButton() {
                  const selectors = [
                    '.chat.active .sidebar-back-button',
                    '.chat.active .topbar button.btn-icon.tgico-left',
                    '.chat.active .topbar .btn-icon.tgico-left',
                    '.topbar .sidebar-back-button',
                    '.topbar button.btn-icon[class*="left"]',
                    '.topbar button[aria-label*="Back" i]'
                  ];
                  for (const sel of selectors) {
                    const els = document.querySelectorAll(sel);
                    for (const el of els) {
                      if (!el.isConnected || !el.getClientRects().length) continue;
                      const rect = el.getBoundingClientRect();
                      const st = getComputedStyle(el);
                      if (rect.width > 10 && rect.height > 10 && rect.left >= -5 && rect.right <= window.innerWidth && st.display !== 'none' && st.visibility !== 'hidden') {
                        return el;
                      }
                    }
                  }
                  return null;
                }

                function dispatchFullTap(el) {
                  if (!el) return;
                  try {
                    const rect = el.getBoundingClientRect();
                    const cx = Math.round(rect.left + rect.width / 2);
                    const cy = Math.round(rect.top + rect.height / 2);
                    const opts = { bubbles: true, cancelable: true, view: window, clientX: cx, clientY: cy };
                    try { el.dispatchEvent(new PointerEvent('pointerdown', Object.assign({ pointerId: 1, pointerType: 'touch', isPrimary: true }, opts))); } catch (_) {}
                    try { el.dispatchEvent(new MouseEvent('mousedown', opts)); } catch (_) {}
                    try { el.dispatchEvent(new PointerEvent('pointerup', Object.assign({ pointerId: 1, pointerType: 'touch', isPrimary: true }, opts))); } catch (_) {}
                    try { el.dispatchEvent(new MouseEvent('mouseup', opts)); } catch (_) {}
                    el.click();
                  } catch (_) {
                    try { el.click(); } catch (__) {}
                  }
                }

                async function switchToBotChat(botHandle, matchTerms, myToken) {
                  if (isActiveChatMatching(matchTerms)) {
                    return true;
                  }

                  logTg('Switching chat to @' + botHandle + '...', 'INFO');

                  // On mobile view, open chat list first if back button is visible
                  const chatListEl = document.querySelector('#chatlist-container, .chatlist-top, .sidebar-left .chatlist');
                  const chatListVisible = chatListEl && chatListEl.getBoundingClientRect().right > 40 && chatListEl.getBoundingClientRect().left >= -10;
                  if (!chatListVisible) {
                    const backBtn = findVisibleMobileBackButton();
                    if (backBtn) {
                      dispatchFullTap(backBtn);
                      await sleep(750);
                    }
                  }

                  for (let attempt = 0; attempt < 6; attempt++) {
                    if (!isAutoActive(myToken)) return false;
                    const chatRows = document.querySelectorAll('#chatlist-container a.row, .chatlist-chat, a.row[data-peer-id], .sidebar-left a.row');
                    for (const chat of chatRows) {
                      const titleEl = chat.querySelector('.peer-title, .title, [class*="title"]');
                      const titleText = (titleEl ? titleEl.innerText : '').replace(/\s+/g, ' ').trim().toLowerCase();
                      if (titleText && matchTerms.some(t => titleText.includes(t.toLowerCase()))) {
                        chat.scrollIntoView({ block: 'center' });
                        await sleep(150);
                        dispatchFullTap(chat);
                        for (let w = 0; w < 12; w++) {
                          await sleep(250);
                          if (isActiveChatMatching(matchTerms)) {
                            logTg('Switched to ' + titleText + '!', 'SUCCESS');
                            return true;
                          }
                        }
                      }
                    }
                    await sleep(400);
                  }

                  // Fallback: direct hash + reload if Web K didn't switch the active chat DOM
                  const targetUrl = 'https://web.telegram.org/k/#@' + botHandle;
                  logTg('Reloading into @' + botHandle + '...', 'WARN');
                  window.location.href = targetUrl;
                  await sleep(1400);
                  if (isActiveChatMatching(matchTerms)) {
                    return true;
                  }
                  window.location.reload();
                  return false;
                }

                async function waitForBotChatReady(matchTerms, myToken) {
                  for (let i = 0; i < 30; i++) {
                    if (!isAutoActive(myToken)) return false;
                    const txt = document.body?.innerText || '';
                    if (!txt.includes('Updating') && (!matchTerms || isActiveChatMatching(matchTerms))) break;
                    await sleep(500);
                  }
                  await sleep(900);
                  return isAutoActive(myToken) && (!matchTerms || isActiveChatMatching(matchTerms));
                }

                async function runTaskL1Flow(myToken) {
                  const takslyTerms = ['taksly', 'taskl1'];
                  logTg('Starting Taksly Bot flow...', 'INFO');
                  const switched = await switchToBotChat('Taskl1_bot', takslyTerms, myToken);
                  if (!switched || !(await waitForBotChatReady(takslyTerms, myToken))) return;

                  const step1Ok = await executeStepWithVerify(
                    'Tasks / Cancel (Taksly)',
                    () => isActiveChatMatching(takslyTerms) ? findTaskOrHandleCancel() : null,
                    () => isActiveChatMatching(takslyTerms) && !!findDynamicAmountButton(),
                    false,
                    myToken
                  );
                  if (!step1Ok || !isAutoActive(myToken)) return;

                  const step2Ok = await executeStepWithVerify(
                    'Amount button ($0.0...)',
                    () => isActiveChatMatching(takslyTerms) ? findDynamicAmountButton() : null,
                    () => isActiveChatMatching(takslyTerms) && !!findDynamicCreateInstButtonTaskL1(),
                    false,
                    myToken
                  );
                  if (!step2Ok || !isAutoActive(myToken)) return;

                  const step3Ok = await executeStepWithVerify(
                    'Create Inst (Taksly)',
                    () => isActiveChatMatching(takslyTerms) ? findDynamicCreateInstButtonTaskL1() : null,
                    () => isActiveChatMatching(takslyTerms) && !!findFinalStartButton(),
                    false,
                    myToken
                  );
                  if (!step3Ok || !isAutoActive(myToken)) return;

                  const allLoginsBefore = getAllLoginsOnScreen();
                  const lastLoginBefore = allLoginsBefore.length > 0 ? allLoginsBefore[allLoginsBefore.length - 1] : '';

                  const step4Ok = await executeStepWithVerify(
                    'Final Start button (Taksly)',
                    () => isActiveChatMatching(takslyTerms) ? findFinalStartButton() : null,
                    () => {
                      if (!isActiveChatMatching(takslyTerms)) return false;
                      const cur = getAllLoginsOnScreen();
                      const latest = cur.length > 0 ? cur[cur.length - 1] : '';
                      return latest && latest !== lastLoginBefore;
                    },
                    true,
                    myToken
                  );
                  if (!step4Ok || !isAutoActive(myToken)) return;

                  logTg('Waiting for new Login username...', 'INFO');
                  for (let i = 0; i < 60; i++) {
                    if (!isAutoActive(myToken)) return;
                    const curLogins = getAllLoginsOnScreen();
                    const latestLogin = curLogins.length > 0 ? curLogins[curLogins.length - 1] : '';
                    if (latestLogin && latestLogin !== lastLoginBefore) {
                      logTg('Captured username: ' + latestLogin, 'SUCCESS');
                      if (window.AndroidTgBridge && typeof window.AndroidTgBridge.onUsernameCaptured === 'function') {
                        window.AndroidTgBridge.onUsernameCaptured(latestLogin);
                      }
                      await runPayGoeasyFlow(myToken);
                      return;
                    }
                    await sleep(500);
                  }
                }

                async function runPayGoeasyFlow(myToken) {
                  const paygoTerms = ['paygobot', 'paygoeasy', 'paygo'];
                  logTg('Starting PayGoBot email flow...', 'INFO');
                  const switched = await switchToBotChat('PayGoeasy_bot', paygoTerms, myToken);
                  if (!switched || !(await waitForBotChatReady(paygoTerms, myToken))) return;

                  const hasCookiesOrCreate = () =>
                    isActiveChatMatching(paygoTerms) && (!!findCookiesButtonPayGo() || !!findCreateInstButtonPayGo() || !!findFinalStartButton());

                  if (!hasCookiesOrCreate()) {
                    const step1Ok = await executeStepWithVerify(
                      'Tasks / Cancel (PayGoBot)',
                      () => isActiveChatMatching(paygoTerms) ? findTaskOrHandleCancel() : null,
                      () => hasCookiesOrCreate(),
                      false,
                      myToken
                    );
                    if (!step1Ok || !isAutoActive(myToken)) return;
                  }

                  if (findCookiesButtonPayGo() && !findCreateInstButtonPayGo() && !findFinalStartButton()) {
                    const cookiesStepOk = await executeStepWithVerify(
                      'Cookies (PayGoBot)',
                      () => isActiveChatMatching(paygoTerms) ? findCookiesButtonPayGo() : null,
                      () => isActiveChatMatching(paygoTerms) && (!!findCreateInstButtonPayGo() || !!findFinalStartButton()),
                      false,
                      myToken
                    );
                    if (!cookiesStepOk || !isAutoActive(myToken)) return;
                  }

                  if (findCreateInstButtonPayGo() && !findFinalStartButton()) {
                    const step2Ok = await executeStepWithVerify(
                      'Create Inst (2FA)',
                      () => isActiveChatMatching(paygoTerms) ? findCreateInstButtonPayGo() : null,
                      () => isActiveChatMatching(paygoTerms) && !!findFinalStartButton(),
                      false,
                      myToken
                    );
                    if (!step2Ok || !isAutoActive(myToken)) return;
                  }

                  const allEmailsBefore = getAllEmailsOnScreen();
                  const lastEmailBefore = allEmailsBefore.length > 0 ? allEmailsBefore[allEmailsBefore.length - 1] : '';

                  const step3Ok = await executeStepWithVerify(
                    'Final Start button (PayGoBot)',
                    () => isActiveChatMatching(paygoTerms) ? findFinalStartButton() : null,
                    () => {
                      if (!isActiveChatMatching(paygoTerms)) return false;
                      const cur = getAllEmailsOnScreen();
                      const latest = cur.length > 0 ? cur[cur.length - 1] : '';
                      return latest && latest !== lastEmailBefore;
                    },
                    true,
                    myToken
                  );
                  if (!step3Ok || !isAutoActive(myToken)) return;

                  logTg('Waiting for new Email...', 'INFO');
                  for (let i = 0; i < 45; i++) {
                    if (!isAutoActive(myToken)) return;
                    const curEmails = getAllEmailsOnScreen();
                    const latestEmail = curEmails.length > 0 ? curEmails[curEmails.length - 1] : '';
                    if (latestEmail && latestEmail !== lastEmailBefore) {
                      const st = readBridgeState();
                      const existingBlocked = Array.isArray(st.igBlockedOtps) ? st.igBlockedOtps : [];
                      const blockedSet = new Set([
                        ...existingBlocked,
                        ...extractSixDigitCodesFromText(getChatAreaText())
                      ]);
                      logTg('Captured Email: ' + latestEmail + ' -> Opening Main Browser!', 'SUCCESS');
                      if (window.AndroidTgBridge && typeof window.AndroidTgBridge.onEmailCaptured === 'function') {
                        window.AndroidTgBridge.onEmailCaptured(latestEmail, JSON.stringify([...blockedSet]));
                      }
                      return;
                    }
                    await sleep(350);
                  }
                }

                async function runPayGoOtpFlow(myToken) {
                  const paygoTerms = ['paygobot', 'paygoeasy', 'paygo'];
                  logTg('OTP requested -> switching to PayGoBot...', 'INFO');
                  const switched = await switchToBotChat('PayGoeasy_bot', paygoTerms, myToken);
                  if (!switched || !(await waitForBotChatReady(paygoTerms, myToken))) return;

                  const st = readBridgeState();
                  const savedBlocked = Array.isArray(st.igBlockedOtps) ? st.igBlockedOtps : [];
                  const blockedOldCodes = new Set(
                    [st.igOtp, st.igLastFilledOtp, ...savedBlocked].filter(c => /^[0-9]{6}$/.test(String(c)))
                  );

                  const chatTextBefore = getChatAreaText();
                  const allOtpsBefore = extractSixDigitCodesFromText(chatTextBefore);
                  allOtpsBefore.forEach(c => blockedOldCodes.add(c));

                  if (window.AndroidTgBridge && typeof window.AndroidTgBridge.updateBlockedOtps === 'function') {
                    window.AndroidTgBridge.updateBlockedOtps(JSON.stringify([...blockedOldCodes]));
                  }

                  const snapshotBeforeClick = getChatSnapshotCount();
                  const codeCountBeforeClick = allOtpsBefore.length;

                  let codeBtn = null;
                  for (let i = 0; i < 30; i++) {
                    if (!isAutoActive(myToken)) return;
                    codeBtn = findGetCodeButton();
                    if (codeBtn && codeBtn.getClientRects().length > 0) {
                      break;
                    }
                    await sleep(800);
                  }

                  let getCodeClickedAt = Date.now();
                  if (codeBtn) {
                    const latestBeforeClick = extractSixDigitCodesFromText(getChatAreaText());
                    latestBeforeClick.forEach(c => blockedOldCodes.add(c));
                    if (window.AndroidTgBridge && typeof window.AndroidTgBridge.updateBlockedOtps === 'function') {
                      window.AndroidTgBridge.updateBlockedOtps(JSON.stringify([...blockedOldCodes]));
                    }
                    codeBtn.scrollIntoView({ block: 'center' });
                    await sleep(250);
                    getCodeClickedAt = Date.now();
                    logTg('Clicking Get code button once...', 'SUCCESS');
                    codeBtn.click();
                    await waitForMessageDelivery(6000, myToken);
                  } else {
                    logTg('Get code button not found; listening for new OTP...', 'WARN');
                  }

                  for (let attempt = 0; attempt < 120; attempt++) {
                    if (!isAutoActive(myToken)) return;
                    if (Date.now() - getCodeClickedAt < 1500) {
                      await sleep(400);
                      continue;
                    }
                    if ((document.body.innerText || '').includes('Updating')) {
                      await sleep(900);
                      continue;
                    }

                    const currentChatText = getChatAreaText();
                    const currentCodes = extractSixDigitCodesFromText(currentChatText);
                    const currentSnapshot = getChatSnapshotCount();
                    const chatChangedAfterClick = currentSnapshot !== snapshotBeforeClick || currentCodes.length > codeCountBeforeClick;

                    const freshCandidates = currentCodes.filter(c => !blockedOldCodes.has(c));
                    const newestFreshOtp = freshCandidates.length > 0 ? freshCandidates[freshCandidates.length - 1] : null;

                    if (newestFreshOtp && chatChangedAfterClick) {
                      blockedOldCodes.add(newestFreshOtp);
                      logTg('Fresh OTP captured: ' + newestFreshOtp + ' -> Returning to Main Browser!', 'SUCCESS');
                      if (window.AndroidTgBridge && typeof window.AndroidTgBridge.onOtpCaptured === 'function') {
                        window.AndroidTgBridge.onOtpCaptured(newestFreshOtp, JSON.stringify([...blockedOldCodes]));
                      }
                      return;
                    }
                    await sleep(2000);
                  }
                  logTg('Timeout waiting for fresh OTP.', 'ERROR');
                }

                function findMessageInputF2() {
                  const activeContainers = [
                    '.chat.active .chat-input div.input-message-input[contenteditable="true"]',
                    '.chat-input div.input-message-input[contenteditable="true"]',
                    'div.input-message-input[contenteditable="true"]'
                  ];
                  for (const sel of activeContainers) {
                    const elements = document.querySelectorAll(sel);
                    for (const el of elements) {
                      if (!el.isConnected || !el.getClientRects().length) continue;
                      const r = el.getBoundingClientRect();
                      const st = getComputedStyle(el);
                      if (r.width > 20 && r.height > 10 && r.right > 0 && r.left < window.innerWidth && st.display !== 'none' && st.visibility !== 'hidden') {
                        return el;
                      }
                    }
                  }
                  return null;
                }

                function findSendButtonF2() {
                  const selectors = [
                    '.chat.active .chat-input button.btn-send',
                    '.chat.active .btn-send-container button.btn-send',
                    '.chat.active .chat-input button.btn-circle.send',
                    '.chat.active .btn-send',
                    '.chat-input button.btn-send',
                    '.chat-input button.btn-circle.send',
                    '.btn-send-container button.btn-send',
                    'button.btn-send',
                    'button.btn-circle.send',
                    '.btn-send',
                    'button.send',
                    '.chat-input button[aria-label*="Send" i]'
                  ];
                  for (const selector of selectors) {
                    const elements = document.querySelectorAll(selector);
                    for (const el of elements) {
                      if (!el.isConnected || !el.getClientRects().length || el.disabled) continue;
                      const cls = (el.className || '').toString().toLowerCase();
                      if (cls.includes('record') || cls.includes('microphone') || cls.includes('btn-scheduled')) continue;
                      const st = getComputedStyle(el);
                      if (st.display === 'none' || st.visibility === 'hidden' || st.pointerEvents === 'none' || parseFloat(st.opacity) < 0.2) {
                        continue;
                      }
                      const r = el.getBoundingClientRect();
                      if (r.width >= 18 && r.height >= 18 && r.right > 0 && r.left < window.innerWidth + 10) {
                        return el;
                      }
                    }
                  }
                  return null;
                }

                async function sendTextRobustF2(textToSend, myToken) {
                  let input = null;
                  for (let i = 0; i < 100; i++) {
                    if (!isAutoActive(myToken)) return false;
                    input = findMessageInputF2();
                    if (input) break;
                    await sleep(60);
                  }
                  if (!input) return false;

                  dispatchFullTap(input);
                  input.focus();
                  await sleep(80);

                  try {
                    const selection = window.getSelection();
                    const range = document.createRange();
                    range.selectNodeContents(input);
                    selection.removeAllRanges();
                    selection.addRange(range);
                    document.execCommand('insertText', false, textToSend);
                  } catch (_) {}

                  const currentAfterExec = (input.innerText || input.textContent || '').trim();
                  if (!currentAfterExec) {
                    input.textContent = textToSend;
                  }

                  try {
                    input.dispatchEvent(new InputEvent('input', {
                      bubbles: true,
                      cancelable: true,
                      composed: true,
                      inputType: 'insertText',
                      data: textToSend
                    }));
                  } catch (_) {
                    input.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
                  }
                  input.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
                  input.dispatchEvent(new KeyboardEvent('keyup', { bubbles: true, cancelable: true, key: 'a' }));

                  // Wait for mobile microphone icon to morph into the Send paper-plane button
                  for (let attempt = 0; attempt < 8; attempt++) {
                    if (!isAutoActive(myToken)) return false;
                    await sleep(300);

                    const remainingText = (input.innerText || input.textContent || '').trim();
                    if (remainingText.length === 0) {
                      logTg('Cookie message sent (input cleared)!', 'SUCCESS');
                      return true;
                    }

                    const sendBtn = findSendButtonF2();
                    if (sendBtn) {
                      logTg('Clicking mobile Send button (attempt ' + (attempt + 1) + ')...', 'INFO');
                      dispatchFullTap(sendBtn);
                      const innerIcon = sendBtn.querySelector('span, svg, .tgico-send');
                      if (innerIcon) {
                        try { innerIcon.click(); } catch (_) {}
                      }
                      await sleep(350);
                    }

                    const afterTapText = (input.innerText || input.textContent || '').trim();
                    if (afterTapText.length === 0) {
                      logTg('Cookie message sent via Send button!', 'SUCCESS');
                      return true;
                    }

                    ['keydown', 'keypress', 'keyup'].forEach(eventName => {
                      input.dispatchEvent(new KeyboardEvent(eventName, {
                        key: 'Enter',
                        code: 'Enter',
                        keyCode: 13,
                        which: 13,
                        shiftKey: false,
                        bubbles: true,
                        cancelable: true,
                        composed: true
                      }));
                    });
                    await sleep(250);

                    if ((input.innerText || input.textContent || '').trim().length === 0) {
                      logTg('Cookie message sent via Enter!', 'SUCCESS');
                      return true;
                    }
                  }

                  return (input.innerText || input.textContent || '').trim().length === 0;
                }

                function findAccountRegisteredButton() {
                  const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
                  const matches = [...elements].filter(el => {
                    if (!isRealTelegramButtonF2(el)) return false;
                    if (!isInRecentBubblesOrKeyboard(el, 3)) return false;
                    const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                    return /Account registered/i.test(text);
                  });
                  if (matches.length === 0) return null;
                  matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
                  return matches[0];
                }

                function countSuccessMessages(text) {
                  const matches = text.match(/account successfully created|your report has been received|report has been received/gi);
                  return matches ? matches.length : 0;
                }

                function countOutgoingBubblesInActiveChat() {
                  const scope = document.querySelector('.chat.active') || document;
                  return scope.querySelectorAll('.bubble.is-out').length;
                }

                async function runCookieSenderFlow(cookies, myToken) {
                  const takslyTerms = ['taksly', 'taskl1'];
                  logTg('Sending Instagram cookies to Taksly Bot...', 'INFO');
                  const switched = await switchToBotChat('Taskl1_bot', takslyTerms, myToken);
                  if (!switched || !(await waitForBotChatReady(takslyTerms, myToken))) return;

                  let sentCookies = false;
                  for (let attempt = 0; attempt < 200; attempt++) {
                    if (!isAutoActive(myToken)) return;
                    if (!isActiveChatMatching(takslyTerms)) {
                      const ok = await switchToBotChat('Taskl1_bot', takslyTerms, myToken);
                      if (!ok) return;
                    }
                    const incoming = getActiveIncomingBubbles();
                    const recentText = incoming.slice(-3).map(b => b.innerText || b.textContent || '').join('\n').toLowerCase();
                    const chatText = getChatAreaText().toLowerCase();
                    if (recentText.includes('please send the account') || chatText.includes('please send the account')) {
                      await sleep(450);
                      sentCookies = await sendTextRobustF2(cookies, myToken);
                      if (sentCookies) {
                        logTg('Cookies pasted & sent. Waiting for Account registered button...', 'SUCCESS');
                        break;
                      }
                    }
                    await sleep(250);
                  }

                  if (!sentCookies) {
                    logTg('Could not send cookies to Taksly Bot.', 'WARN');
                    return;
                  }

                  for (let attempt = 0; attempt < 250; attempt++) {
                    if (!isAutoActive(myToken)) return;
                    const btn = findAccountRegisteredButton();
                    if (btn) {
                      const incomingBefore = getActiveIncomingBubbles();
                      const initialIncomingCount = incomingBefore.length;
                      const initialLastIncomingText = initialIncomingCount > 0
                        ? (incomingBefore[initialIncomingCount - 1].innerText || '').replace(/\s+/g, ' ').trim()
                        : '';
                      const initialSuccessCount = countSuccessMessages(getChatAreaText());
                      const initialOutCount = countOutgoingBubblesInActiveChat();

                      logTg('Clicking Account registered...', 'SUCCESS');
                      dispatchFullTap(btn);

                      let replyConfirmed = false;
                      let retriedTap = false;

                      for (let w = 0; w < 240; w++) {
                        if (!isAutoActive(myToken)) return;
                        await sleep(500);

                        const currentChatText = getChatAreaText();
                        const currentSuccessCount = countSuccessMessages(currentChatText);
                        const incomingNow = getActiveIncomingBubbles();
                        const lastIncomingNow = incomingNow.length > 0
                          ? (incomingNow[incomingNow.length - 1].innerText || '').replace(/\s+/g, ' ').trim()
                          : '';

                        const hasNewIncomingBubble =
                          incomingNow.length > initialIncomingCount &&
                          lastIncomingNow.length > 0 &&
                          !/press the button to confirm registration/i.test(lastIncomingNow);

                        const hasModifiedReply =
                          lastIncomingNow !== initialLastIncomingText &&
                          /received|created|confirmed|approved|success|please wait|task|menu/i.test(lastIncomingNow);

                        if (currentSuccessCount > initialSuccessCount || hasNewIncomingBubble || hasModifiedReply) {
                          replyConfirmed = true;
                          logTg('Bot reply/confirmation received! Restarting from Tasks (no refresh)...', 'SUCCESS');
                          break;
                        }

                        // Retry tap once if outgoing click didn't send yet after 8s
                        if (!retriedTap && w === 16 && countOutgoingBubblesInActiveChat() === initialOutCount) {
                          const retryBtn = findAccountRegisteredButton();
                          if (retryBtn) {
                            retriedTap = true;
                            logTg('Retrying Account registered tap...', 'WARN');
                            dispatchFullTap(retryBtn);
                          }
                        }
                      }

                      if (!replyConfirmed) {
                        logTg('Timed out waiting for Account registered confirmation reply.', 'WARN');
                        return;
                      }

                      if (window.AndroidTgBridge && typeof window.AndroidTgBridge.onCookiesConfirmed === 'function') {
                        window.AndroidTgBridge.onCookiesConfirmed();
                      }
                      readBridgeState();
                      await sleep(650);
                      setTimeout(() => {
                        if (isAutoActive() && typeof window.__tgCheckAndDispatch === 'function') {
                          window.__tgCheckAndDispatch();
                        }
                      }, 250);
                      return;
                    }
                    await sleep(250);
                  }
                }

                let lastPhaseHandled = '';
                let lastHashHandled = '';

                window.__tgForceStartChain = async function() {
                  const st = readBridgeState();
                  if (!st.autoEnabled) return;
                  window.__tgRunToken++;
                  window.__tgBusy = false;
                  window.__tgLastCycleId = -1;
                  lastPhaseHandled = '';
                  lastHashHandled = '';
                  window.__tgCheckAndDispatch();
                };

                window.__tgCheckAndDispatch = async function() {
                  const st = readBridgeState();
                  if (!st.autoEnabled) return;

                  const hash = (location.hash || '').toLowerCase();
                  const phase = st.phase || 'IDLE';
                  const cid = typeof st.cycleId === 'number' ? st.cycleId : 0;

                  if (phase === 'RUNNING_TASKL1' && cid !== window.__tgLastCycleId && window.__tgBusy) {
                    window.__tgRunToken++;
                    window.__tgBusy = false;
                  }
                  if (window.__tgBusy) return;

                  // 1. Cookie submission takes highest priority
                  if (phase === 'SEND_COOKIES' && st.capturedCookies) {
                    window.__tgBusy = true;
                    const myToken = ++window.__tgRunToken;
                    try {
                      await runCookieSenderFlow(st.capturedCookies, myToken);
                    } finally {
                      window.__tgBusy = false;
                    }
                    return;
                  }

                  // 2. OTP request takes next priority
                  if (phase === 'NEED_OTP') {
                    window.__tgBusy = true;
                    const myToken = ++window.__tgRunToken;
                    try {
                      await runPayGoOtpFlow(myToken);
                    } finally {
                      window.__tgBusy = false;
                    }
                    return;
                  }

                  // 3. Running Taskl1 chain (explicitly started, reset after human check, or auto-looping on Taskl1_bot)
                  if ((phase === 'RUNNING_TASKL1' && cid !== window.__tgLastCycleId) || (phase === 'IDLE' && hash.includes('taskl1_bot') && lastHashHandled !== hash)) {
                    window.__tgLastCycleId = cid;
                    lastHashHandled = hash;
                    lastPhaseHandled = phase;
                    window.__tgBusy = true;
                    const myToken = ++window.__tgRunToken;
                    try {
                      await runTaskL1Flow(myToken);
                    } finally {
                      window.__tgBusy = false;
                    }
                    return;
                  }

                  // 4. Running PayGo email capture if user/state is already in RUNNING_PAYGO
                  if (phase === 'RUNNING_PAYGO' && st.igUser && !st.igEmail && lastPhaseHandled !== phase) {
                    lastPhaseHandled = phase;
                    window.__tgBusy = true;
                    const myToken = ++window.__tgRunToken;
                    try {
                      await runPayGoeasyFlow(myToken);
                    } finally {
                      window.__tgBusy = false;
                    }
                  }
                };

                window.addEventListener('hashchange', () => {
                  setTimeout(() => { window.__tgCheckAndDispatch(); }, 600);
                });

                setInterval(() => {
                  window.__tgCheckAndDispatch();
                }, 1200);

                setTimeout(() => {
                  window.__tgCheckAndDispatch();
                }, 1500);
              } catch (_) {}
            })();
        """.trimIndent()
    }
}
