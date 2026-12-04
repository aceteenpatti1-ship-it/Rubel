// ==UserScript==
// @name         Telegram V60 & Instagram Cookie Saver Combined Flow
// @namespace    local.tg.instagram.fullflow
// @version      133.48
// @description  Secure One-Time License Key Lock + Telegram V60 Direct Task Start + Instagram Signup/OTP + Auto Error Detection & Full State Reset Human Verification Flow (Strict Post-Click Fresh OTP Only)
// @match        https://web.telegram.org/*
// @match        https://www.instagram.com/accounts/*
// @match        https://www.instagram.com/*
// @run-at       document-start
// @grant        GM_openInTab
// @grant        GM_setValue
// @grant        GM_getValue
// @grant        GM_xmlhttpRequest
// @grant        GM.cookie
// @grant        window.close
// @connect      script.google.com
// @connect      script.googleusercontent.com
// ==/UserScript==

(function () {
  'use strict';

  const APPS_URL = 'https://script.google.com/macros/s/AKfycbwKDe6kMA-COdPaoYGSYUrbhYBZdbPzkiZkSGcctpU58pebv01LxEMQ0HTigc7hWv2T/exec';

  function verifyAndRun() {
    const isVerified = GM_getValue('app_license_verified', false);
    if (isVerified) {
      startMainScript();
    } else {
      showLicenseModal();
    }
  }

  function showLicenseModal() {
    if (document.getElementById('license-modal-overlay')) return;

    const overlay = document.createElement('div');
    overlay.id = 'license-modal-overlay';
    overlay.style.cssText = 'position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; background: rgba(0, 0, 0, 0.9) !important; z-index: 2147483647 !important; display: flex !important; align-items: center !important; justify-content: center !important; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif !important;';

    const box = document.createElement('div');
    box.style.cssText = 'background: #1c1c1e !important; color: #ffffff !important; padding: 26px !important; border-radius: 14px !important; border: 2px solid #0095f6 !important; width: 360px !important; box-shadow: 0 10px 30px rgba(0,0,0,0.8) !important; text-align: center !important; box-sizing: border-box !important;';

    box.innerHTML = `
      <div style="font-size: 18px; font-weight: bold; color: #00ff88; margin-bottom: 8px;">Script License Verification</div>
      <div style="font-size: 12px; color: #aaa; margin-bottom: 16px; line-height: 1.4;">Please enter your valid license key to activate. Each key can be used only once per device.</div>
      <input type="text" id="license-key-input" placeholder="Enter License Key..." style="width: 100% !important; padding: 10px !important; background: #111 !important; color: #00ffcc !important; font-family: monospace !important; font-size: 13px !important; border: 1px solid #444 !important; border-radius: 8px !important; margin-bottom: 14px !important; outline: none !important; box-sizing: border-box !important;">
      <button id="license-submit-btn" style="width: 100% !important; padding: 11px !important; background: #0095f6 !important; color: white !important; border: none !important; border-radius: 8px !important; font-weight: bold !important; font-size: 13px !important; cursor: pointer !important;">Activate Script</button>
      <div id="license-status-msg" style="font-size: 11px; margin-top: 12px; color: #ffcc00; min-height: 16px;"></div>
    `;

    overlay.appendChild(box);
    const appendTarget = document.body || document.documentElement;
    appendTarget.appendChild(overlay);

    document.getElementById('license-submit-btn').onclick = () => {
      const keyVal = document.getElementById('license-key-input').value.trim();
      const statusDiv = document.getElementById('license-status-msg');

      if (!keyVal) {
        statusDiv.style.color = '#ff5555';
        statusDiv.textContent = 'Please enter a license key.';
        return;
      }

      statusDiv.style.color = '#ffcc00';
      statusDiv.textContent = 'Verifying key with server...';

      const requestUrl = APPS_URL + '?key=' + encodeURIComponent(keyVal) + '&deviceId=browser_device';

      GM_xmlhttpRequest({
        method: 'GET',
        url: requestUrl,
        onload: function(response) {
          try {
            let res = JSON.parse(response.responseText);

            if (res.status === 'SUCCESS' || res.success || res.status === 'valid' || res.valid === true) {
              statusDiv.style.color = '#00ff88';
              statusDiv.textContent = 'License verified successfully! Starting script...';
              GM_setValue('app_license_key', keyVal);
              GM_setValue('app_license_verified', true);
              setTimeout(() => { overlay.remove(); startMainScript(); }, 1000);
            } else {
              statusDiv.style.color = '#ff5555';
              statusDiv.textContent = res.message || 'Invalid or already used license key!';
            }
          } catch (e) {
            statusDiv.style.color = '#ff5555';
            statusDiv.textContent = 'Server response error. Please check Apps Script deployment.';
          }
        },
        onerror: function() {
          statusDiv.style.color = '#ff5555';
          statusDiv.textContent = 'Connection error. Please check network.';
        }
      });
    };
  }

  function startMainScript() {
    const currentUrl = location.href;
    const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));

    // =========================================================================
    // TELEGRAM AUTOMATION SECTION
    // =========================================================================
    if (currentUrl.includes('web.telegram.org')) {

      // -------------------------------------------------------------------------
      // PART 1: TELEGRAM V60 AUTOMATION (Taskl1 -> PayGoeasy -> Instagram Flow)
      // -------------------------------------------------------------------------
      if (!window.__TG_V60_RUNNING__) {
        window.__TG_V60_RUNNING__ = true;

        let debugBox = null;
        let debugContent = null;
        let taskClicked = false;
        let step2faClicked = false;
        let finalStartClicked = false;
        let credentialsCaptured = false;

        function log(message, type = 'INFO') {
          console.log('[TG V60]', message);

          if (!debugContent) return;

          const colors = {
            INFO: '#00ffff',
            SUCCESS: '#00ff88',
            WARN: '#ffcc00',
            ERROR: '#ff5555'
          };

          const line = document.createElement('div');
          line.style.cssText =
            'padding:3px 0;border-bottom:1px solid #292929;white-space:pre-wrap;overflow-wrap:anywhere;';

          const time = document.createElement('span');
          time.style.color = '#999';
          time.textContent = '[' + new Date().toLocaleTimeString() + '] ';

          const label = document.createElement('span');
          label.style.color = colors[type] || '#fff';
          label.textContent = '[' + type + '] ';

          const msg = document.createElement('span');
          msg.textContent = String(message);

          line.append(time, label, msg);
          debugContent.appendChild(line);

          while (debugContent.children.length > 150) {
            debugContent.firstElementChild.remove();
          }

          debugContent.scrollTop = debugContent.scrollHeight;
        }

        function createDebugBox() {
          if (document.getElementById('tg-v60-debug')) {
            debugBox = document.getElementById('tg-v60-debug');
            return;
          }

          debugBox = document.createElement('div');
          debugBox.id = 'tg-v60-debug';

          debugBox.style.cssText = `
            position: fixed !important;
            left: 15px !important;
            bottom: 20px !important;
            width: 340px !important;
            max-width: 90vw !important;
            height: 260px !important;
            max-height: 40vh !important;
            min-height: 130px !important;
            box-sizing: border-box !important;
            z-index: 2147483647 !important;
            display: flex !important;
            flex-direction: column !important;
            overflow: hidden !important;
            background: rgba(0,0,0,.96) !important;
            color: white !important;
            border: 2px solid #0095f6 !important;
            border-radius: 11px !important;
            box-shadow: 0 5px 20px #0009 !important;
            font: 11px monospace !important;
          `;

          const header = document.createElement('div');
          header.textContent = 'TG V60 DEBUG (DRAG HERE)';
          header.style.cssText = `
            flex-shrink: 0 !important;
            padding: 8px !important;
            background: #151515 !important;
            color: #ffcc00 !important;
            font-weight: bold !important;
            border-bottom: 1px solid #444 !important;
            cursor: move !important;
            touch-action: none !important;
            user-select: none !important;
          `;

          debugContent = document.createElement('div');
          debugContent.style.cssText = `
            flex: 1 !important;
            min-height: 0 !important;
            overflow-y: auto !important;
            overflow-x: hidden !important;
            padding: 8px !important;
            color: #00ffcc !important;
            line-height: 1.5 !important;
            overflow-wrap: anywhere !important;
          `;

          const footer = document.createElement('div');
          footer.style.cssText =
            'display: flex !important; gap: 5px !important; padding: 5px !important; background: #151515 !important; flex-shrink: 0 !important;';

          function addButton(label, callback) {
            const b = document.createElement('button');
            b.textContent = label;
            b.style.cssText = `
              flex: 1 !important;
              padding: 7px 2px !important;
              color: white !important;
              background: #222 !important;
              border: 1px solid #0095f6 !important;
              border-radius: 5px !important;
              font-size: 10px !important;
              cursor: pointer !important;
            `;
            b.onclick = callback;
            footer.appendChild(b);
          }

          addButton('CHECK LAYOUT', checkLayout);

          addButton('CLEAR LOG', () => {
            debugContent.replaceChildren();
            log('Log cleared.', 'SUCCESS');
          });

          let minimized = false;

          addButton('MINIMIZE', () => {
            minimized = !minimized;

            debugContent.style.display =
              minimized ? 'none' : 'block';

            if (footer.children[0]) {
              footer.children[0].style.display = minimized ? 'none' : 'block';
            }
            if (footer.children[1]) {
              footer.children[1].style.display = minimized ? 'none' : 'block';
            }

            debugBox.style.height =
              minimized ? '38px' : '260px';

            if (footer.children[2]) {
              footer.children[2].textContent = minimized ? 'EXPAND' : 'MINIMIZE';
            }
          });

          debugBox.append(header, debugContent, footer);

          const appendTarget = document.body || document.documentElement;
          appendTarget.appendChild(debugBox);

          let dragging = false;
          let pointerId = null;
          let sx = 0, sy = 0, ix = 0, iy = 0;

          header.addEventListener('pointerdown', e => {
            if (e.pointerType === 'mouse' && e.button !== 0) return;

            dragging = true;
            pointerId = e.pointerId;

            sx = e.clientX;
            sy = e.clientY;

            ix = debugBox.offsetLeft;
            iy = debugBox.offsetTop;

            header.setPointerCapture(e.pointerId);
            e.preventDefault();
          });

          header.addEventListener('pointermove', e => {
            if (!dragging || e.pointerId !== pointerId) return;

            debugBox.style.left =
              (ix + e.clientX - sx) + 'px';

            debugBox.style.top =
              (iy + e.clientY - sy) + 'px';

            debugBox.style.bottom = 'auto';
          });

          function stopDrag(e) {
            if (e.pointerId !== pointerId) return;
            dragging = false;
            pointerId = null;
          }

          header.addEventListener('pointerup', stopDrag);
          header.addEventListener('pointercancel', stopDrag);

          log('Small debug box initialized.', 'SUCCESS');
        }

        function checkLayout() {
          const html = document.documentElement;
          const body = document.body;

          log('========== LAYOUT REPORT ==========');

          const values = {
            screenWidth: screen.width,
            innerWidth: innerWidth,
            clientWidth: html.clientWidth,
            htmlScrollWidth: html.scrollWidth,
            bodyScrollWidth: body.scrollWidth,
            scrollX: scrollX
          };

          Object.entries(values).forEach(([k, v]) => {
            log(k + ': ' + v);
          });

          if (html.scrollWidth > html.clientWidth + 5) {
            log('Horizontal overflow detected!', 'ERROR');
          } else {
            log('No significant HTML overflow.', 'SUCCESS');
          }

          log('========== END REPORT ==========');
        }

        function createFloatingButton() {
          if (document.getElementById('tg-v60-open')) return;

          const btn = document.createElement('button');

          btn.id = 'tg-v60-open';
          btn.textContent = 'Chain Start';

          btn.style.cssText = `
            position: fixed !important;
            top: 70px !important;
            right: 12px !important;
            z-index: 2147483646 !important;
            padding: 10px 14px !important;
            background: #0095f6 !important;
            color: white !important;
            border: 1px solid white !important;
            border-radius: 8px !important;
            font: bold 12px sans-serif !important;
            cursor: pointer !important;
            box-shadow: 0 4px 12px rgba(0,0,0,0.4) !important;
          `;

          btn.addEventListener('click', async e => {
            e.stopPropagation();
            log('Chain Start clicked manually. Resetting states & starting flow...', 'SUCCESS');

            GM_setValue('ig_email', '');
            GM_setValue('ig_user', '');
            GM_setValue('ig_otp', '');
            GM_setValue('ig_old_otp', '');
            GM_setValue('ig_blocked_otps', '[]');
            GM_setValue('ig_last_filled_otp', '');
            GM_setValue('ig_otp_started', false);
            GM_setValue('paygo_redirected', false);
            GM_setValue('ig_home_opened', false);
            GM_setValue('focus_instagram_tab', false);
            GM_setValue('standalone_ig_cookies', '');
            GM_setValue('standalone_key_sent', false);
            GM_setValue('standalone_cookie_sent', false);
            window.__TG_COOKIE_LOCK__ = false;

            taskClicked = false;
            step2faClicked = false;
            finalStartClicked = false;

            const hash = location.hash.toLowerCase();
            if (hash.includes('taskl1_bot')) {
              await runTaskL1Flow();
            } else if (hash.includes('paygoeasy_bot')) {
              await runPayGoeasyFlow();
            } else {
              log('Please open Taskl1 or PayGoeasy bot first.', 'WARN');
            }
          });

          const appendTarget = document.body || document.documentElement;
          appendTarget.appendChild(btn);

          log('Floating chain button initialized.', 'SUCCESS');
        }

        async function clickPayGoBotInSidebar() {
          log('Searching for PayGoBot in chat list via DOM click...');

          for (let attempt = 0; attempt < 30; attempt++) {
            let chats = document.querySelectorAll('a.row, .chatlist-chat, [class*="chat"], div');

            for (let chat of chats) {
              let titleEl = chat.querySelector('.peer-title, .title, [class*="title"]');
              if (titleEl && titleEl.innerText.trim().toLowerCase().includes('paygobot')) {
                log('PayGoBot found in chat list! Executing click...', 'SUCCESS');

                ['mousedown', 'mouseup', 'click'].forEach(eventType => {
                  chat.dispatchEvent(new MouseEvent(eventType, {
                    bubbles: true,
                    cancelable: true
                  }));
                });

                chat.click();
                await sleep(1500);
                return true;
              }
            }
            await sleep(500);
          }

          log('PayGoBot not found in chat list, falling back to GM_openInTab...', 'WARN');
          GM_openInTab('https://web.telegram.org/k/#@PayGoeasy_bot', { active: true });
          return false;
        }

        async function waitForMessageDelivery(timeoutMs = 15000) {
          log('Waiting for message delivery (checking network status/checkmark)...');
          const startTime = Date.now();

          while (Date.now() - startTime < timeoutMs) {
            const outBubbles = document.querySelectorAll('.bubble.is-out, .message.is-out, [class*="is-out"]');
            if (outBubbles.length > 0) {
              const latestBubble = outBubbles[outBubbles.length - 1];
              const text = latestBubble.innerText || latestBubble.textContent || '';

              if (text.includes('/start') || text.includes('ZCWW') || text.length < 50) {
                const hasClock = latestBubble.querySelector('.icon-message-clock, [class*="clock"], [class*="pending"]');
                const hasCheck = latestBubble.querySelector('.icon-message-check, [class*="check"], [class*="status"]');

                if (hasCheck || !hasClock) {
                  await sleep(300);
                  log('Message successfully delivered (checkmark verified).', 'SUCCESS');
                  return true;
                }
              }
            }
            await sleep(300);
          }

          log('Message delivery wait timeout reached, proceeding anyway...', 'WARN');
          return true;
        }

        function isRealTelegramButton(el) {
          if (!el || !el.isConnected || !el.getClientRects().length) return false;
          if (el.closest('.is-out')) return false;
          if (
            el.closest('.chat-input-control') ||
            el.classList.contains('chat-input-control-button') ||
            el.closest('.bot-commands, .btn-menu, .menu-wrapper, .autocomplete-helper, .topbar, .sidebar-left, #tg-v60-debug, #tg-v60-open')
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
          const reOtp = new RegExp('(?:^|[^0-9])([0-9]{6})(?=$|[^0-9])', 'g');
          return [...text.matchAll(reOtp)].map(m => m[1].trim());
        }

        function getSavedBlockedCodes() {
          try {
            const raw = GM_getValue('ig_blocked_otps', '[]');
            const parsed = JSON.parse(raw);
            return Array.isArray(parsed) ? parsed.filter(c => /^[0-9]{6}$/.test(String(c))) : [];
          } catch (_) {
            return [];
          }
        }

        function saveBlockedCodes(codesSet) {
          const arr = [...codesSet].filter(c => /^[0-9]{6}$/.test(String(c)));
          GM_setValue('ig_blocked_otps', JSON.stringify(arr));
        }

        function findTasksButton() {
          const elements = document.querySelectorAll(
            'button, div[role="button"], .reply-markup-button'
          );

          const matches = [...elements].filter(el => {
            if (!isRealTelegramButton(el)) return false;

            const text = (
              el.innerText || el.textContent || ''
            ).replace(/\s+/g, ' ').trim();

            return /tasks/i.test(text);
          });

          matches.sort((a, b) =>
            (a.getBoundingClientRect().width *
             a.getBoundingClientRect().height) -
            (b.getBoundingClientRect().width *
             b.getBoundingClientRect().height)
          );

          return matches[0] || null;
        }

        function findCancelButton() {
          const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
          const reCancel = new RegExp('cancel', 'i');
          const matches = [...elements].filter(el => {
            if (!isRealTelegramButton(el)) return false;
            const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            return reCancel.test(text);
          });
          if (matches.length === 0) return null;
          matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
          return matches[0];
        }

        function findReturnToMainMenuButton() {
          const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
          const reReturn = new RegExp('return to main menu|main menu|menu', 'i');
          const matches = [...elements].filter(el => {
            if (!isRealTelegramButton(el)) return false;
            const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            return reReturn.test(text);
          });
          if (matches.length === 0) return null;
          matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
          return matches[0];
        }

        function isCookieFlowBlocked() {
          return !!(GM_getValue('standalone_ig_cookies', '') || window.__TG_COOKIE_LOCK__);
        }

        function findTaskOrHandleCancel() {
          if (isCookieFlowBlocked()) {
            return null;
          }

          const taskBtn = findTasksButton();
          if (taskBtn) return taskBtn;

          const cancelBtn = findCancelButton();
          if (cancelBtn) {
            if (!cancelBtn._clicked) {
              cancelBtn._clicked = true;
              log('Tasks button not found. Clicking Cancel button first...', 'WARN');
              cancelBtn.click();
              setTimeout(() => { delete cancelBtn._clicked; }, 3000);
            }
            return null;
          }

          const returnMenuBtn = findReturnToMainMenuButton();
          if (returnMenuBtn) {
            if (!returnMenuBtn._clicked) {
              returnMenuBtn._clicked = true;
              log('Cancel not found. Clicking Return to main menu...', 'WARN');
              returnMenuBtn.click();
              setTimeout(() => { delete returnMenuBtn._clicked; }, 3000);
            }
          }

          return null;
        }

        function findCreateInstButtonPayGo() {
          const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
          const reCreate2fa = new RegExp('Create Inst \\(2FA\\)', 'i');
          const matches = [...elements].filter(el => {
            if (!isRealTelegramButton(el)) return false;
            const text = (el.innerText || el.textContent || '').trim();
            return reCreate2fa.test(text);
          });
          if (matches.length === 0) return null;
          matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
          return matches[0];
        }

        function findDynamicAmountButton() {
          const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
          const reAmount = new RegExp('\\(\\s*\\$\\s*0\\.0\\d+\\s*\\)', 'i');
          const reExclude = new RegExp('2fa|create\\s*inst', 'i');
          const matches = [...elements].filter(el => {
            if (!isRealTelegramButton(el)) return false;
            const text = (el.innerText || el.textContent || '').trim();
            if (reExclude.test(text)) return false;
            return reAmount.test(text);
          });
          if (matches.length === 0) return null;
          matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
          return matches[0];
        }

        function findDynamicCreateInstButtonTaskL1() {
          const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
          const reCreate = new RegExp('Create Inst', 'i');
          const rePrice = new RegExp('\\$\\s*0\\.0\\d+', 'i');
          const reStartCreate = new RegExp('^Create Inst', 'i');
          const reExclude2fa = new RegExp('2fa', 'i');

          const matches = [...elements].filter(el => {
            if (!isRealTelegramButton(el)) return false;
            const text = (el.innerText || el.textContent || '').trim();
            if (reExclude2fa.test(text)) return false;
            return (reCreate.test(text) && rePrice.test(text)) || reStartCreate.test(text);
          });
          if (matches.length === 0) {
            const fallback = [...elements].filter(el => {
              if (!isRealTelegramButton(el)) return false;
              const text = (el.innerText || el.textContent || '').trim();
              if (reExclude2fa.test(text)) return false;
              return reStartCreate.test(text);
            });
            if (fallback.length > 0) {
              fallback.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
              return fallback[0];
            }
            return null;
          }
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
          const reExactStart = new RegExp('^Start$', 'i');
          const reIconStart = new RegExp('^(?!/)\\S*\\s*Start$', 'i');

          const filterStartButtons = (list) => [...new Set(list)].filter(el => {
            if (!isRealTelegramButton(el)) return false;
            const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            if (!text || text.startsWith('/') || /\/start/i.test(text)) return false;
            return text === 'Start' || reExactStart.test(text) || reIconStart.test(text);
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
          const reGetCode = new RegExp('Get\\s*code', 'i');
          const matches = [...elements].filter(el => {
            if (!isRealTelegramButton(el)) return false;
            const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            return reGetCode.test(text);
          });
          if (matches.length === 0) return null;
          matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
          return matches[0];
        }

        function getAllEmailsOnScreen() {
          const reEmail = new RegExp('Email:\\s*([a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,})', 'gi');
          const bodyText = getChatAreaText() + '\n' + (document.body.innerText || '');
          return [...bodyText.matchAll(reEmail)].map(m => m[1].trim());
        }

        function getAllLoginsOnScreen() {
          const reLogin = new RegExp('Login:\\s*([^\\s\\n]+)', 'gi');
          const bodyText = getChatAreaText() + '\n' + (document.body.innerText || '');
          return [...bodyText.matchAll(reLogin)].map(m => m[1].trim());
        }

        async function executeStepWithVerify(stepName, findBtnFn, isConfirmedFn, fastPoll = false) {
          log('Searching for ' + stepName + '...');

          const pollDelay = fastPoll ? 80 : 400;
          const maxSearch = fastPoll ? 150 : 120;
          const isFinalStartStep = /Final Start button/i.test(stepName);

          let btn = null;
          for (let i = 0; i < maxSearch; i++) {
            if (isCookieFlowBlocked()) return false;
            btn = findBtnFn();
            if (btn) break;
            await sleep(pollDelay);
          }

          if (!btn) {
            log(stepName + ' not found.', 'ERROR');
            return false;
          }

          if (isFinalStartStep) {
            await sleep(400);
          }

          let startButtonClicked = false;

          for (let attempt = 1; attempt <= 30; attempt++) {
            if (isCookieFlowBlocked()) return false;
            btn = findBtnFn();

            if (!btn) {
              if (isFinalStartStep) {
                if (startButtonClicked && isConfirmedFn()) {
                  log(stepName + ' confirmed after click!', 'SUCCESS');
                  return true;
                }
                log('Waiting for Start button action to take effect...', 'WARN');
                await sleep(1000);
                continue;
              } else {
                if (isConfirmedFn()) {
                  log(stepName + ' confirmed!', 'SUCCESS');
                  return true;
                }
                await sleep(1000);
                continue;
              }
            }

            const beforeSnap = getChatSnapshotCount();
            const clickTarget = btn.closest('button, .reply-markup-button') || btn;
            const targetText = (clickTarget.innerText || clickTarget.textContent || '').replace(/\s+/g, ' ').trim();
            log(stepName + ' found [' + clickTarget.tagName + '.' + (clickTarget.className || '') + ' | "' + targetText + '"]. Clicking (Attempt ' + attempt + ')...', 'SUCCESS');

            if (isFinalStartStep) {
              startButtonClicked = true;
            }

            clickTarget.click();

            await waitForMessageDelivery(5000);

            const waitChecks = isFinalStartStep ? 15 : 20;
            for (let w = 0; w < waitChecks; w++) {
              await sleep(250);
              if (isConfirmedFn()) {
                log(stepName + ' confirmed successfully!', 'SUCCESS');
                return true;
              }
            }

            const afterSnap = getChatSnapshotCount();
            if (afterSnap !== beforeSnap && isConfirmedFn()) {
              log(stepName + ' confirmed!', 'SUCCESS');
              return true;
            }

            log(stepName + ' not confirmed yet. Retrying...', 'WARN');
          }

          return false;
        }

        async function runTaskL1Flow() {
          if (isCookieFlowBlocked()) return;

          GM_setValue('ig_user', '');
          GM_setValue('ig_email', '');
          GM_setValue('ig_otp', '');
          GM_setValue('ig_old_otp', '');
          GM_setValue('ig_blocked_otps', '[]');
          GM_setValue('ig_last_filled_otp', '');

          const step1Ok = await executeStepWithVerify(
            'Tasks or Cancel/Menu button (Taskl1)',
            findTaskOrHandleCancel,
            () => !!findDynamicAmountButton()
          );
          if (!step1Ok || isCookieFlowBlocked()) return;

          const step2Ok = await executeStepWithVerify(
            'Dynamic amount button ($0.0...)',
            findDynamicAmountButton,
            () => !!findDynamicCreateInstButtonTaskL1()
          );
          if (!step2Ok || isCookieFlowBlocked()) return;

          const step3Ok = await executeStepWithVerify(
            'Dynamic Create Inst button',
            findDynamicCreateInstButtonTaskL1,
            () => !!findFinalStartButton()
          );
          if (!step3Ok || isCookieFlowBlocked()) return;

          const allLoginsBefore = getAllLoginsOnScreen();
          const lastLoginBefore = allLoginsBefore.length > 0 ? allLoginsBefore[allLoginsBefore.length - 1] : '';

          const step4Ok = await executeStepWithVerify(
            'Final Start button (Taskl1)',
            findFinalStartButton,
            () => {
              const current = getAllLoginsOnScreen();
              const latestLogin = current.length > 0 ? current[current.length - 1] : '';
              return latestLogin && latestLogin !== lastLoginBefore;
            },
            true
          );
          if (!step4Ok || isCookieFlowBlocked()) return;

          log('Waiting for strictly NEW Login username from Taskl1 bot...');
          for (let i = 0; i < 60; i++) {
            const currentLogins = getAllLoginsOnScreen();
            const latestLogin = currentLogins.length > 0 ? currentLogins[currentLogins.length - 1] : '';

            if (latestLogin && latestLogin !== lastLoginBefore) {
              credentialsCaptured = true;
              log('TASKL1 SUCCESS!\nUser: ' + latestLogin, 'SUCCESS');

              GM_setValue('ig_user', latestLogin);

              log('Switching to PayGoBot via sidebar click...', 'SUCCESS');
              await clickPayGoBotInSidebar();
              break;
            }
            await sleep(500);
          }
        }

        async function runPayGoeasyFlow() {
          if (taskClicked) return;

          const step1Ok = await executeStepWithVerify(
            'Tasks or Cancel/Menu button (PayGoeasy)',
            findTaskOrHandleCancel,
            () => !!findCreateInstButtonPayGo()
          );
          if (!step1Ok) return;
          taskClicked = true;

          const step2Ok = await executeStepWithVerify(
            'Create Inst (2FA) button',
            findCreateInstButtonPayGo,
            () => !!findFinalStartButton()
          );
          if (!step2Ok) return;
          step2faClicked = true;

          const allEmailsBefore = getAllEmailsOnScreen();
          const lastEmailBefore = allEmailsBefore.length > 0 ? allEmailsBefore[allEmailsBefore.length - 1] : '';

          const step3Ok = await executeStepWithVerify(
            'Final Start button',
            findFinalStartButton,
            () => {
              const current = getAllEmailsOnScreen();
              const latestEmail = current.length > 0 ? current[current.length - 1] : '';
              return latestEmail && latestEmail !== lastEmailBefore;
            },
            true
          );
          if (!step3Ok) return;
          finalStartClicked = true;

          log('Waiting for strictly NEW Email from PayGoeasy bot...');
          for (let i = 0; i < 40; i++) {
            const currentEmails = getAllEmailsOnScreen();
            const latestEmail = currentEmails.length > 0 ? currentEmails[currentEmails.length - 1] : '';

            if (latestEmail && latestEmail !== lastEmailBefore) {
              credentialsCaptured = true;
              log('PAYGOEASY SUCCESS!\nNew Email: ' + latestEmail, 'SUCCESS');

              const preExistingCodes = new Set([
                ...getSavedBlockedCodes(),
                ...extractSixDigitCodesFromText(getChatAreaText())
              ]);
              const arrPre = [...preExistingCodes];
              const lastExistingCode = arrPre.length > 0 ? arrPre[arrPre.length - 1] : '';

              GM_setValue('ig_email', latestEmail);
              GM_setValue('ig_old_otp', lastExistingCode);
              saveBlockedCodes(preExistingCodes);
              GM_setValue('ig_otp', '');
              GM_setValue('ig_last_filled_otp', '');

              log('Redirecting to Instagram Signup page immediately...', 'SUCCESS');
              GM_openInTab('https://www.instagram.com/accounts/emailsignup/', { active: true });
              window.close();
              break;
            }
            await sleep(300);
          }
        }

        // [STRICT FRESH OTP FIX] Get code ক্লিকের আগের সব পুরনো কোড লক করে কেবল ক্লিকের পর আসা নতুন OTP ক্যাপচার
        async function runPayGoOtpFlow() {
          log('Waiting for PayGoeasy bot chat to fully load and stabilize after OTP redirect...');

          for (let i = 0; i < 40; i++) {
            const updatingStatus = (document.body.innerText || '').includes('Updating');
            if (!updatingStatus) {
              log('Telegram chat fully synchronized.', 'SUCCESS');
              break;
            }
            await sleep(1000);
          }
          await sleep(2000);

          const savedOldOtp = String(GM_getValue('ig_old_otp', '') || '').trim();
          const savedCurrentOtp = String(GM_getValue('ig_otp', '') || '').trim();
          const savedFilledOtp = String(GM_getValue('ig_last_filled_otp', '') || '').trim();
          const savedBlockedList = getSavedBlockedCodes();

          const blockedOldCodes = new Set(
            [savedOldOtp, savedCurrentOtp, savedFilledOtp, ...savedBlockedList].filter(c => /^[0-9]{6}$/.test(c))
          );

          const chatTextBefore = getChatAreaText();
          const allOtpsBefore = extractSixDigitCodesFromText(chatTextBefore);
          allOtpsBefore.forEach(code => blockedOldCodes.add(code));
          saveBlockedCodes(blockedOldCodes);

          const snapshotBeforeClick = getChatSnapshotCount();
          const codeCountBeforeClick = allOtpsBefore.length;

          log('Blocked pre-existing codes count: ' + blockedOldCodes.size);
          log('Searching for Get code button...');

          let codeBtn = null;
          for (let i = 0; i < 30; i++) {
            codeBtn = findGetCodeButton();
            if (codeBtn && codeBtn.getClientRects().length > 0) {
              log('Get code button found. Clicking ONCE strictly...', 'SUCCESS');
              break;
            }
            await sleep(1000);
          }

          let getCodeClickedAt = 0;

          if (codeBtn) {
            const latestBeforeClick = extractSixDigitCodesFromText(getChatAreaText());
            latestBeforeClick.forEach(c => blockedOldCodes.add(c));
            saveBlockedCodes(blockedOldCodes);

            codeBtn.scrollIntoView({ block: 'center' });
            await sleep(300);

            getCodeClickedAt = Date.now();
            codeBtn.click();

            await waitForMessageDelivery(6000);
            log('Get code clicked at ' + new Date(getCodeClickedAt).toLocaleTimeString() + '. Waiting strictly for NEW post-click OTP...', 'SUCCESS');
          } else {
            getCodeClickedAt = Date.now();
            log('Get code button not found. Waiting strictly for new incoming OTP after baseline...', 'WARN');
          }

          let otpCaptured = false;

          for (let attempt = 0; attempt < 120; attempt++) {
            if (Date.now() - getCodeClickedAt < 1500) {
              await sleep(400);
              continue;
            }

            if ((document.body.innerText || '').includes('Updating')) {
              await sleep(1000);
              continue;
            }

            const currentChatText = getChatAreaText();
            const currentCodes = extractSixDigitCodesFromText(currentChatText);
            const currentSnapshot = getChatSnapshotCount();
            const chatChangedAfterClick = currentSnapshot !== snapshotBeforeClick || currentCodes.length > codeCountBeforeClick;

            const freshCandidates = currentCodes.filter(code => !blockedOldCodes.has(code));
            const newestFreshOtp = freshCandidates.length > 0 ? freshCandidates[freshCandidates.length - 1] : null;

            if (newestFreshOtp && chatChangedAfterClick) {
              log('NEW FRESH OTP CAPTURED SUCCESSFULLY!\nCode: ' + newestFreshOtp, 'SUCCESS');
              blockedOldCodes.add(newestFreshOtp);
              saveBlockedCodes(blockedOldCodes);

              GM_setValue('ig_otp', newestFreshOtp);
              GM_setValue('ig_old_otp', newestFreshOtp);
              GM_setValue('focus_instagram_tab', true);

              otpCaptured = true;

              log('Closing this Telegram tab to return focus to Instagram OTP tab...', 'SUCCESS');
              await sleep(5);
              window.close();
              break;
            }

            await sleep(2500);
          }

          if (!otpCaptured) {
            log('Timeout waiting for fresh OTP code.', 'ERROR');
          }
        }

        function initializeTelegram() {
          createDebugBox();
          createFloatingButton();
          setInterval(() => {
            createDebugBox();
            createFloatingButton();
          }, 2000);

          log('Telegram V60 Chain initialized (Direct Task Start Mode).', 'SUCCESS');
          checkLayout();

          let lastCheckedHash = '';

          const checkAndRunBotFlow = async () => {
            const currentHash = location.hash.toLowerCase();

            if (isCookieFlowBlocked() && currentHash.includes('taskl1_bot')) {
              return;
            }

            if (currentHash === lastCheckedHash) return;

            if (currentHash.includes('taskl1_bot')) {
              lastCheckedHash = currentHash;
              log('Taskl1 Bot detected. Waiting for chat DOM stability after reload...');

              GM_setValue('ig_email', '');
              GM_setValue('ig_user', '');
              GM_setValue('ig_otp', '');
              GM_setValue('ig_old_otp', '');
              GM_setValue('ig_blocked_otps', '[]');
              GM_setValue('ig_last_filled_otp', '');
              GM_setValue('ig_otp_started', false);
              GM_setValue('paygo_redirected', false);
              GM_setValue('ig_home_opened', false);
              GM_setValue('focus_instagram_tab', false);

              await sleep(5000);
              if (isCookieFlowBlocked()) return;
              await runTaskL1Flow();

            } else if (currentHash.includes('paygoeasy_bot')) {
              lastCheckedHash = currentHash;
              log('PayGoeasy bot detected. Waiting for chat DOM stability...');
              const userDone = GM_getValue('ig_user');
              const emailDone = GM_getValue('ig_email');

              if (userDone && !emailDone) {
                log('User captured from Taskl1. Preparing PayGoeasy flow...');
                await sleep(2000);
                await runPayGoeasyFlow();

              } else if (emailDone && userDone && !GM_getValue('ig_otp_started')) {
                GM_setValue('ig_otp_started', true);
                setTimeout(async () => {
                  await runPayGoOtpFlow();
                }, 2000);
              } else {
                log('Open Taskl1 bot first to begin chain.');
              }
            }
          };

          checkAndRunBotFlow();

          window.addEventListener('hashchange', () => {
            checkAndRunBotFlow();
          });

          setInterval(() => {
            const currentHash = location.hash.toLowerCase();
            if (currentHash !== lastCheckedHash && (currentHash.includes('taskl1_bot') || currentHash.includes('paygoeasy_bot'))) {
              checkAndRunBotFlow();
            }
          }, 2000);

          log('Diagnostic system ready.', 'SUCCESS');
        }

        window.addEventListener('error', e => {
          log('JavaScript error: ' + e.message, 'ERROR');
        });

        window.addEventListener('unhandledrejection', e => {
          log('Promise error: ' + String(e.reason), 'ERROR');
        });

        if (document.readyState === 'loading') {
          window.addEventListener('DOMContentLoaded', initializeTelegram);
        } else {
          initializeTelegram();
        }
      }

      // -------------------------------------------------------------------------
      // PART 2: TELEGRAM COOKIE SENDER AUTOMATION
      // -------------------------------------------------------------------------
      if (!window.__TG_COOKIE_SENDER_RUNNING__) {
        window.__TG_COOKIE_SENDER_RUNNING__ = true;

        function findMessageInputF2() {
          const elements = document.querySelectorAll('div.input-message-input[contenteditable="true"]');
          return [...elements].find(el => el.isConnected && el.getClientRects().length > 0) || null;
        }

        function findSendButtonF2() {
          const selectors = [
            'button.btn-send',
            '.btn-send',
            'button.send',
            '.button-send',
            'button[class*="send"]',
            'div[class*="send"]'
          ];
          for (const selector of selectors) {
            const elements = document.querySelectorAll(selector);
            for (const el of elements) {
              if (el.isConnected && el.getClientRects().length > 0 && !el.disabled) {
                return el;
              }
            }
          }
          return null;
        }

        async function sendTextRobustF2(textToSend) {
          let input = null;
          for (let i = 0; i < 100; i++) {
            input = findMessageInputF2();
            if (input) break;
            await sleep(50);
          }

          if (!input) return false;

          input.focus();

          const selection = window.getSelection();
          const range = document.createRange();
          range.selectNodeContents(input);
          selection.removeAllRanges();
          selection.addRange(range);

          document.execCommand('insertText', false, textToSend);
          input.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
          await sleep(150);

          let sendBtn = findSendButtonF2();
          if (sendBtn) {
            sendBtn.click();
            await sleep(150);
          }

          ['keydown', 'keypress', 'keyup'].forEach(eventName => {
            input.dispatchEvent(new KeyboardEvent(eventName, {
              key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true, composed: true
            }));
          });

          await sleep(200);
          sendBtn = findSendButtonF2();
          if (sendBtn && (input.innerText || '').trim() === textToSend) {
            sendBtn.click();
          }

          return true;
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

        function findAccountRegisteredButton() {
          const elements = document.querySelectorAll('button, div[role="button"], .reply-markup-button');
          const reRegistered = new RegExp('Account registered', 'i');

          const matches = [...elements].filter(el => {
            if (!isRealTelegramButtonF2(el)) return false;
            const text = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            return reRegistered.test(text);
          });

          if (matches.length === 0) return null;
          matches.sort((a, b) => b.getBoundingClientRect().top - a.getBoundingClientRect().top);
          return matches[0];
        }

        function countSuccessMessages(text) {
          const matches = text.match(/account successfully created|your report has been received/gi);
          return matches ? matches.length : 0;
        }

        async function handleTelegramFlow() {
          const hash = location.hash.toLowerCase();
          if (!hash.includes('taskl1_bot')) return;

          const cookies = GM_getValue('standalone_ig_cookies', '');
          if (!cookies) return;

          window.__TG_COOKIE_LOCK__ = true;

          let cookieSent = GM_getValue('standalone_cookie_sent', false);

          if (!cookieSent) {
            console.log('[TG Script] Waiting strictly for bot prompt: Please send the account:');
            for (let attempt = 0; attempt < 300; attempt++) {
              const bodyText = (document.body.innerText || '').toLowerCase();

              if (bodyText.includes('please send the account')) {
                console.log('[TG Script] Prompt matched! Sending cookies immediately...');
                await sleep(500);
                await sendTextRobustF2(cookies);
                GM_setValue('standalone_cookie_sent', true);
                cookieSent = true;
                break;
              }
              await sleep(200);
            }
          }


          if (cookieSent) {
            console.log('[TG Script] Waiting for Account registered button...');
            for (let attempt = 0; attempt < 300; attempt++) {
              const btn = findAccountRegisteredButton();
              if (btn) {
                const initialSuccessCount = countSuccessMessages(document.body.innerText || '');

                console.log('[TG Script] Clicking Account registered button...');
                btn.click();

                console.log('[TG Script] Waiting strictly for NEW "Account successfully created" reply message...');

                for (let w = 0; w < 120; w++) {
                  await sleep(500);
                  const currentSuccessCount = countSuccessMessages(document.body.innerText || '');
                  if (currentSuccessCount > initialSuccessCount) {
                    console.log('[TG Script] New confirmation received! Refreshing immediately...');
                    break;
                  }
                }

                GM_setValue('standalone_ig_cookies', '');
                GM_setValue('standalone_key_sent', false);
                GM_setValue('standalone_cookie_sent', false);
                GM_setValue('standalone_registered_clicked', false);
                GM_setValue('ig_email', '');
                GM_setValue('ig_user', '');
                GM_setValue('ig_otp', '');
                GM_setValue('ig_old_otp', '');
                GM_setValue('ig_blocked_otps', '[]');
                GM_setValue('ig_last_filled_otp', '');
                GM_setValue('ig_otp_started', false);
                GM_setValue('paygo_redirected', false);
                GM_setValue('ig_home_opened', false);
                GM_setValue('focus_instagram_tab', false);

                await sleep(300);
                location.reload();
                return;
              }
              await sleep(200);
            }
          }
        }

        if (document.readyState === 'loading') {
          window.addEventListener('DOMContentLoaded', () => setTimeout(handleTelegramFlow, 1500));
        } else {
          setTimeout(handleTelegramFlow, 1500);
        }
      }
    }

    // =========================================================================
    // INSTAGRAM AUTOMATION SECTION
    // =========================================================================
    else if (currentUrl.includes('instagram.com')) {

      // -------------------------------------------------------------------------
      // PART 1: INSTAGRAM SUPER-FAST SIGNUP + OTP CONTINUE
      // -------------------------------------------------------------------------
      if (!window.__igSignupV21) {
        window.__igSignupV21 = true;

        const DEFAULT_PASSWORD = '809090';
        let signupSubmitted = false;
        let continueClickedOnce = false;
        let otpFillTimestamp = 0;

        function showIgDebug(msg) {
          let box = document.getElementById('ig-tg-debug-box');
          if (!box && document.body) {
            box = document.createElement('div');
            box.id = 'ig-tg-debug-box';
            box.style.cssText = 'position:fixed;bottom:10px;left:10px;z-index:2147483647;background:rgba(0,0,0,0.9);color:#0ff;padding:8px 12px;border-radius:6px;font:11px monospace;max-width:320px;word-break:break-all;pointer-events:none;box-shadow:0 4px 10px rgba(0,0,0,0.5);';
            document.body.appendChild(box);
          }
          if (box) box.textContent = '[IG AUTO]: ' + msg;
        }

        function visible(el) {
          if (!el || !el.getClientRects().length) return false;
          const s = getComputedStyle(el);
          return s.display !== 'none' && s.visibility !== 'hidden';
        }

        function info(el) {
          return [
            el.placeholder, el.name, el.id,
            el.getAttribute('aria-label'),
            el.getAttribute('autocomplete'),
            el.getAttribute('data-testid')
          ].filter(Boolean).join(' ').toLowerCase();
        }

        const nativeInputSetter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
        const nativeSelectSetter = Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, 'value')?.set;

        function fastFill(el, value) {
          if (!el || el.disabled) return false;
          const text = String(value);
          if (el.value === text) return true;

          el.focus();
          if (nativeInputSetter) nativeInputSetter.call(el, text);
          else el.value = text;

          el.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
          el.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
          return true;
        }

        function fillOTP(el, value) {
          if (!el || !visible(el)) return false;
          const text = String(value);

          el.focus();
          if (nativeInputSetter) nativeInputSetter.call(el, text);
          else el.value = text;

          ['input', 'change', 'keydown', 'keyup', 'keypress'].forEach(eventName => {
            el.dispatchEvent(new Event(eventName, { bubbles: true, composed: true }));
          });

          return true;
        }

        function inputs() {
          return [...document.querySelectorAll('input')]
            .filter(el => visible(el) && !el.disabled);
        }

        function emailField() {
          const list = inputs();
          return list.find(el => {
            const ph = (el.placeholder || '').toLowerCase();
            return ph.includes('mobile number or email') || ph.includes('email');
          }) || list[0] || null;
        }

        function usernameField() {
          const list = inputs();
          return [...list].reverse().find(el => {
            const ph = (el.placeholder || '').toLowerCase();
            return ph.includes('username') || el.name === 'username';
          }) || list[list.length - 1] || null;
        }

        function passwordField() {
          return inputs().find(el => el.type === 'password');
        }

        function otpField() {
          const list = inputs();
          const reOtpField = new RegExp('confirmation code|code|otp|confirmation', 'i');
          return list.find(el => {
            const inf = info(el);
            return el.maxLength === 6 || reOtpField.test(inf);
          }) || null;
        }

        function fastChooseAllDates() {
          const selects = [...document.querySelectorAll('select')].filter(visible);
          if (selects.length < 3) return false;

          const targets = [
            { label: 'month', value: 'January', idx: 0 },
            { label: 'day', value: '1', idx: 1 },
            { label: 'year', value: '1997', idx: 2 }
          ];

          let allDone = true;
          for (const t of targets) {
            const el = selects.find(s => info(s).includes(t.label)) || selects[t.idx];
            if (!el) {
              allDone = false;
              continue;
            }
            const option = [...el.options].find(o =>
              o.text.trim().toLowerCase() === t.value.toLowerCase() ||
              o.value === t.value
            );
            if (!option) {
              allDone = false;
              continue;
            }
            if (el.value !== option.value) {
              if (nativeSelectSetter) nativeSelectSetter.call(el, option.value);
              else el.value = option.value;
              el.dispatchEvent(new Event('input', { bubbles: true }));
              el.dispatchEvent(new Event('change', { bubbles: true }));
            }
          }
          return allDone;
        }

        async function fallbackCustomDate(label, value) {
          const trigger = [...document.querySelectorAll(
            'button,[role="combobox"],[aria-haspopup="listbox"]'
          )].filter(visible).find(b =>
            (b.innerText || '').trim().toLowerCase() === label.toLowerCase()
          );

          if (!trigger) return false;
          trigger.click();

          for (let i = 0; i < 15; i++) {
            const option = [...document.querySelectorAll('[role="option"],[role="menuitem"]')]
              .filter(visible).find(o =>
                (o.innerText || o.textContent || '').trim().toLowerCase() === value.toLowerCase()
              );
            if (option) {
              option.click();
              return true;
            }
            await sleep(50);
          }
          return false;
        }

        function greenCheck(field) {
          if (!field?.isConnected || !field.value.trim()) return false;

          const rect = field.getBoundingClientRect();
          const containers = [
            field.parentElement,
            field.parentElement?.parentElement,
            field.parentElement?.parentElement?.parentElement
          ].filter(Boolean);

          const reBad = new RegExp('unavailable|not available|invalid|error|cross', 'i');
          const reGood = new RegExp('available|success|checkmark|check-icon|valid', 'i');

          for (const container of containers) {
            const icons = [...container.querySelectorAll(
              'svg,[role="img"],[aria-label],[data-testid],[title]'
            )];

            for (const icon of icons) {
              if (!visible(icon)) continue;

              const r = icon.getBoundingClientRect();
              if (
                r.width < 8 || r.height < 8 ||
                Math.abs(r.top + r.height / 2 - (rect.top + rect.height / 2)) > 25 ||
                r.left < rect.right - 35 ||
                r.left > rect.right + 30
              ) continue;

              const description = [
                icon.getAttribute('aria-label'),
                icon.getAttribute('data-testid'),
                icon.getAttribute('title'),
                icon.getAttribute('class'),
                icon.getAttribute('color'),
                icon.getAttribute('style')
              ].join(' ').toLowerCase();

              if (reBad.test(description)) {
                continue;
              }

              if (reGood.test(description)) {
                return true;
              }

              const svg = icon.tagName.toLowerCase() === 'svg'
                ? icon
                : icon.querySelector?.('svg');

              if (svg) {
                const styleText = [
                  getComputedStyle(svg).color,
                  getComputedStyle(svg).fill,
                  getComputedStyle(svg).stroke,
                  ...[...svg.querySelectorAll('*')].flatMap(el => {
                    const s = getComputedStyle(el);
                    return [s.color, s.fill, s.stroke];
                  })
                ].join(' ').toLowerCase();

                const green =
                  /rgb\(\s*(?:0|[0-9]{1,2})\s*,\s*(?:1[0-9]{1,2}|2[0-5][0-9])\s*,\s*(?:0|[0-9]{1,2})\s*\)/.test(styleText) ||
                  /#(?:008000|00a000|00a650|16a34a|22c55e)\b/i.test(styleText);

                if (green) return true;
              }
            }
          }

          return false;
        }

        function findSubmit() {
          const buttons = [...document.querySelectorAll(
            'button[type="submit"],input[type="submit"],button,[role="button"]'
          )].filter(visible);

          const reSubmit = new RegExp('^(submit|sign up|continue|next|confirm|verify)$', 'i');

          return buttons.find(el => {
            const label = (
              (el.innerText || el.textContent || '') + ' ' +
              (el.value || '') + ' ' +
              (el.getAttribute('aria-label') || '')
            ).replace(/\s+/g, ' ').trim().toLowerCase();

            return reSubmit.test(label);
          }) || null;
        }

        function findBlueContinueButton() {
          const candidates = [...document.querySelectorAll('button, div[role="button"], div[tabindex="0"], a[role="button"]')]
            .filter(el => visible(el) && isEnabled(el));

          const reBtnLabel = new RegExp('^(continue|confirm|verify|submit|next)$', 'i');

          const exactMatches = candidates.filter(el => {
            const txt = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            if (!reBtnLabel.test(txt)) return false;
            const rect = el.getBoundingClientRect();
            return rect.width >= 100 && rect.height >= 30;
          });

          if (exactMatches.length > 0) {
            exactMatches.sort((a, b) => b.getBoundingClientRect().width - a.getBoundingClientRect().width);
            return exactMatches[0];
          }

          return candidates.find(el => {
            const txt = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
            return reBtnLabel.test(txt);
          }) || null;
        }

        function isEnabled(el) {
          return !!el &&
            !el.disabled &&
            !el.hasAttribute('disabled') &&
            el.getAttribute('aria-disabled') !== 'true';
        }

        let isHumanVerifyCleaning = false;
        async function checkHumanVerificationAndRestart() {
          if (isHumanVerifyCleaning) return;

          const bodyText = document.body?.innerText || '';
          const reHumanVerify = new RegExp("confirm you're human|confirm your identity|captcha|security check", 'i');

          if (reHumanVerify.test(bodyText)) {
            isHumanVerifyCleaning = true;
            showIgDebug('Human verification (Confirm you\'re human) detected! Waiting 2s...');

            await sleep(2000);

            showIgDebug('Deleting all Instagram cookies before restart...');
            try {
              let cookies = await GM.cookie.list({ url: 'https://www.instagram.com/' });
              if (cookies && cookies.length > 0) {
                for (let c of cookies) {
                  let domain = c.domain;
                  if (domain.startsWith('.')) {
                    domain = domain.substring(1);
                  }
                  let cookieUrl = `https://${domain}${c.path || '/'}`;
                  try {
                    await GM.cookie.delete({
                      url: cookieUrl,
                      name: c.name,
                      domain: c.domain
                    });
                  } catch (delErr) {
                    try {
                      await GM.cookie.delete({
                        url: `https://www.instagram.com${c.path || '/'}`,
                        name: c.name
                      });
                    } catch (e) {}
                  }
                }
              }
            } catch (err) {
              console.error('Error clearing cookies on captcha:', err);
            }

            GM_setValue('ig_email', '');
            GM_setValue('ig_user', '');
            GM_setValue('ig_otp', '');
            GM_setValue('ig_old_otp', '');
            GM_setValue('ig_blocked_otps', '[]');
            GM_setValue('ig_last_filled_otp', '');
            GM_setValue('ig_otp_started', false);
            GM_setValue('paygo_redirected', false);
            GM_setValue('ig_home_opened', false);
            GM_setValue('focus_instagram_tab', false);
            GM_setValue('standalone_ig_cookies', '');
            GM_setValue('standalone_key_sent', false);
            GM_setValue('standalone_cookie_sent', false);
            GM_setValue('standalone_registered_clicked', false);

            showIgDebug('Redirecting back to Taskl1 Bot to restart fresh...');
            await sleep(500);
            window.location.href = 'https://web.telegram.org/k/#@Taskl1_bot';
          }
        }

        async function runSuperFastInstagramTick() {
          const bodyText = document.body?.innerText || '';

          await checkHumanVerificationAndRestart();
          if (isHumanVerifyCleaning) return;

          const reRestriction = new RegExp(
            'we restrict certain activity|protect our community|let us know if you think|please wait a few minutes before you try again|is not available|confirmation code you entered is invalid or has expired',
            'i'
          );
          if (reRestriction.test(bodyText)) {
            showIgDebug('Restriction/Error detected! Redirecting back to Taskl1 Bot to restart...');
            GM_setValue('ig_email', '');
            GM_setValue('ig_user', '');
            GM_setValue('ig_otp', '');
            GM_setValue('ig_old_otp', '');
            GM_setValue('ig_blocked_otps', '[]');
            GM_setValue('ig_last_filled_otp', '');
            GM_setValue('ig_otp_started', false);
            GM_setValue('paygo_redirected', false);
            GM_setValue('ig_home_opened', false);
            GM_setValue('focus_instagram_tab', false);
            GM_setValue('standalone_ig_cookies', '');
            GM_setValue('standalone_key_sent', false);
            GM_setValue('standalone_cookie_sent', false);
            GM_setValue('standalone_registered_clicked', false);

            await sleep(1500);
            window.location.href = 'https://web.telegram.org/k/#@Taskl1_bot';
            return;
          }

          const oField = otpField();
          const reOtpPage = new RegExp('confirmation code|enter the 6-digit code|sent to', 'i');
          const isOtpScreen = !!oField || reOtpPage.test(bodyText);

          if (isOtpScreen && oField) {
            const alreadyRedirected = GM_getValue('paygo_redirected', false);
            if (signupSubmitted && !alreadyRedirected) {
              GM_setValue('paygo_redirected', true);
              showIgDebug('OTP screen verified! Opening PayGoeasy_bot...');
              GM_openInTab('https://web.telegram.org/k/#@PayGoeasy_bot', { active: true });
            }

            const savedOtp = GM_getValue('ig_otp', '');
            const lastFilledOtp = GM_getValue('ig_last_filled_otp', '');

            if (!savedOtp || savedOtp.length !== 6) {
              showIgDebug('OTP page active. Waiting for 6-digit code from Telegram...');
              return;
            }

            if (savedOtp !== lastFilledOtp || oField.value !== savedOtp) {
              showIgDebug('Filling OTP: ' + savedOtp);
              await sleep(300);
              fillOTP(oField, savedOtp);
              GM_setValue('ig_last_filled_otp', savedOtp);
              continueClickedOnce = false;
              otpFillTimestamp = Date.now();
              return;
            }

            if (continueClickedOnce) {
              showIgDebug('OTP Continue clicked.');
              return;
            }

            const elapsed = Date.now() - otpFillTimestamp;
            if (elapsed < 300) {
              showIgDebug('OTP filled. Waiting before clicking Continue...');
              return;
            }

            const btn = findBlueContinueButton();
            if (btn && isEnabled(btn)) {
              continueClickedOnce = true;
              btn.click();
              showIgDebug('OTP Continue clicked!');
            }
            return;
          }

          if (signupSubmitted) return;

          const email = GM_getValue('ig_email', '');
          const username = GM_getValue('ig_user', '');

          if (!email || !username) {
            showIgDebug('Waiting for Telegram credentials...');
            return;
          }

          const eField = emailField();
          const pField = passwordField();
          const uField = usernameField();

          if (eField && eField.value !== email) fastFill(eField, email);
          if (pField && pField.value !== DEFAULT_PASSWORD) fastFill(pField, DEFAULT_PASSWORD);
          if (uField && uField.value !== username) {
            fastFill(uField, username);
            uField.dispatchEvent(new Event('blur', { bubbles: true }));
          }

          const nativeDatesOk = fastChooseAllDates();
          if (!nativeDatesOk) {
            await fallbackCustomDate('Month', 'January');
            await fallbackCustomDate('Day', '1');
            await fallbackCustomDate('Year', '1997');
          }

          if (uField && uField.value === username && greenCheck(uField)) {
            const submit = findSubmit();
            if (submit && isEnabled(submit)) {
              signupSubmitted = true;
              GM_setValue('paygo_redirected', false);
              showIgDebug('All fields filled! Submitting signup...');
              await sleep(400);
              submit.click();
            }
          } else {
            showIgDebug('Instant fill active, waiting for green checkmark...');
          }
        }

        let isTickRunning = false;
        const triggerTick = async () => {
          if (isTickRunning) return;
          isTickRunning = true;
          try {
            await runSuperFastInstagramTick();
          } catch (err) {
            console.error('[IG Auto Error]', err);
          } finally {
            isTickRunning = false;
          }
        };

        const observer = new MutationObserver(() => {
          triggerTick();
        });

        const startObserver = () => {
          if (document.body) {
            observer.observe(document.body, { childList: true, subtree: true });
            triggerTick();
          } else {
            setTimeout(startObserver, 50);
          }
        };

        startObserver();
        setInterval(triggerTick, 200);
      }

      // -------------------------------------------------------------------------
      // PART 2: AUTO CAPTURE COOKIES -> DELETE ALL IG COOKIES -> REDIRECT TO BOT
      // -------------------------------------------------------------------------
      if (!window.__igAutoCookieCaptureRunning) {
        window.__igAutoCookieCaptureRunning = true;
        let isCapturingCookies = false;

        function isLoggedIn() {
          const path = location.pathname;
          const isAuthPage = path.includes('/accounts/login') || path.includes('/accounts/emailsignup');
          const hasNav = document.querySelector('nav, svg[aria-label="Home"], a[href="/"], [role="navigation"]');
          return !isAuthPage && (hasNav || path === '/' || path.includes('/direct') || path.includes('/explore'));
        }

        async function autoCaptureAndRedirect() {
          if (isCapturingCookies) return;
          isCapturingCookies = true;

          try {
            let box = document.getElementById('ig-tg-debug-box');
            if (box) box.textContent = '[IG AUTO]: Account created! Capturing cookies automatically...';

            await sleep(1500);

            let cookies = await GM.cookie.list({ url: 'https://www.instagram.com/' });

            if (cookies && cookies.length > 0) {
              let cookieHeader = cookies.map(c => `${c.name}=${c.value}`).join('; ');

              if (cookieHeader.includes('sessionid=')) {
                GM_setValue('standalone_ig_cookies', cookieHeader);
                GM_setValue('standalone_key_sent', false);
                GM_setValue('standalone_cookie_sent', false);
                GM_setValue('standalone_registered_clicked', false);

                if (box) box.textContent = '[IG AUTO]: Cookies saved! Deleting browser cookies...';

                for (let c of cookies) {
                  let domain = c.domain;
                  if (domain.startsWith('.')) {
                    domain = domain.substring(1);
                  }
                  let cookieUrl = `https://${domain}${c.path || '/'}`;

                  try {
                    await GM.cookie.delete({
                      url: cookieUrl,
                      name: c.name,
                      domain: c.domain
                    });
                  } catch (delErr) {
                    try {
                      await GM.cookie.delete({
                        url: `https://www.instagram.com${c.path || '/'}`,
                        name: c.name
                      });
                    } catch (e) {
                      console.warn('Failed to delete cookie:', c.name, e);
                    }
                  }
                }

                if (box) box.textContent = '[IG AUTO]: Cookies deleted! Redirecting to Taskl1 Bot...';

                await sleep(500);
                window.location.href = 'https://web.telegram.org/k/#@Taskl1_bot';
              } else {
                isCapturingCookies = false;
              }
            } else {
              isCapturingCookies = false;
            }
          } catch (error) {
            console.error('[IG Cookie Auto Capture Error]', error);
            isCapturingCookies = false;
          }
        }

        setInterval(() => {
          if (isLoggedIn()) {
            autoCaptureAndRedirect();
          }
        }, 1000);
      }
    }
  }

  if (document.readyState === 'loading') {
    window.addEventListener('DOMContentLoaded', verifyAndRun);
  } else {
    verifyAndRun();
  }
})();