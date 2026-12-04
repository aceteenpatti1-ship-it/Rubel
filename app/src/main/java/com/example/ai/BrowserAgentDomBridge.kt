package com.example.ai

import org.json.JSONObject

object BrowserAgentDomBridge {

    private const val FIND_ELEMENT_JS_HELPER = """
        function __popupSearchRoot(root, sel) {
          if (!root) return null;
          var direct = root.querySelector(sel);
          if (direct) return direct;
          var all = root.querySelectorAll('*');
          for (var i = 0; i < all.length; i++) {
            if (all[i].shadowRoot) {
              var inShadow = __popupSearchRoot(all[i].shadowRoot, sel);
              if (inShadow) return inShadow;
            }
          }
          return null;
        }
        function __popupFindAgentElement(targetIdx) {
          var sel = '[data-popup-agent-id="' + targetIdx + '"]';
          var found = __popupSearchRoot(document, sel);
          if (found) return { el: found, win: window, doc: document };
          var frames = document.querySelectorAll('iframe');
          for (var f = 0; f < frames.length; f++) {
            try {
              var fDoc = frames[f].contentDocument || (frames[f].contentWindow && frames[f].contentWindow.document);
              if (fDoc) {
                found = __popupSearchRoot(fDoc, sel);
                if (found) return { el: found, win: frames[f].contentWindow || window, doc: fDoc };
              }
            } catch (_) {}
          }
          return null;
        }
    """

    fun buildObserveDomScript(): String = """
        (function() {
          try {
            var docs = [{ doc: document, win: window, frameIdx: -1, offsetX: 0, offsetY: 0 }];
            var frames = document.querySelectorAll('iframe');
            for (var f = 0; f < frames.length && docs.length < 5; f++) {
              try {
                var fRect = frames[f].getBoundingClientRect();
                var fDoc = frames[f].contentDocument || (frames[f].contentWindow && frames[f].contentWindow.document);
                if (fDoc && fDoc.body) {
                  docs.push({
                    doc: fDoc,
                    win: frames[f].contentWindow || window,
                    frameIdx: f,
                    offsetX: Math.round(fRect.left || 0),
                    offsetY: Math.round(fRect.top || 0)
                  });
                }
              } catch (_) {}
            }

            function clearMarkers(root) {
              if (!root) return;
              var old = root.querySelectorAll('[data-popup-agent-id]');
              for (var k = 0; k < old.length; k++) {
                old[k].removeAttribute('data-popup-agent-id');
              }
              var all = root.querySelectorAll('*');
              for (var i = 0; i < all.length; i++) {
                if (all[i].shadowRoot) clearMarkers(all[i].shadowRoot);
              }
            }

            for (var d = 0; d < docs.length; d++) {
              clearMarkers(docs[d].doc);
            }

            function resolveLabel(docObj, el) {
              try {
                var id = el.getAttribute('id');
                if (id) {
                  var lbl = docObj.querySelector('label[for="' + CSS.escape(id) + '"]');
                  if (lbl) {
                    var t = (lbl.innerText || lbl.textContent || '').replace(/\s+/g, ' ').trim();
                    if (t) return t.substring(0, 60);
                  }
                }
                var parentLabel = el.closest && el.closest('label');
                if (parentLabel) {
                  var pt = (parentLabel.innerText || parentLabel.textContent || '').replace(/\s+/g, ' ').trim();
                  if (pt) return pt.substring(0, 60);
                }
              } catch (_) {}
              return '';
            }

            var selector = 'a[href], button, input, textarea, select, [role="button"], [role="link"], [role="textbox"], [role="combobox"], [role="checkbox"], [role="switch"], [role="tab"], [role="menuitem"], [contenteditable="true"], [onclick], summary';

            function collectMatches(root, out) {
              if (!root) return;
              try {
                var found = root.querySelectorAll(selector);
                for (var i = 0; i < found.length; i++) {
                  out.push(found[i]);
                }
                var all = root.querySelectorAll('*');
                for (var j = 0; j < all.length; j++) {
                  if (all[j].shadowRoot) collectMatches(all[j].shadowRoot, out);
                }
              } catch (_) {}
            }

            var elements = [];
            var idx = 0;
            var emailSet = {};
            var detectedEmails = [];
            var emailRegex = /[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}/g;

            function collectEmailsFromText(str) {
              if (!str || detectedEmails.length >= 6) return;
              var matches = str.match(emailRegex);
              if (!matches) return;
              for (var m = 0; m < matches.length && detectedEmails.length < 6; m++) {
                var em = matches[m];
                if (!emailSet[em]) {
                  emailSet[em] = true;
                  detectedEmails.push(em);
                }
              }
            }

            function scanDocs(maxTopOffset, maxCount) {
              for (var d = 0; d < docs.length && elements.length < maxCount; d++) {
                var entry = docs[d];
                var curDoc = entry.doc;
                var curWin = entry.win;
                var candidates = [];
                collectMatches(curDoc, candidates);
                for (var i = 0; i < candidates.length && elements.length < maxCount; i++) {
                  var el = candidates[i];
                  if (el.hasAttribute('data-popup-agent-id')) continue;
                  var style = curWin.getComputedStyle(el);
                  if (!style || style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') continue;
                  var rect = el.getBoundingClientRect();
                  if (rect.width < 4 || rect.height < 4) continue;
                  var vpLeft = Math.round(rect.left + entry.offsetX);
                  var vpTop = Math.round(rect.top + entry.offsetY);
                  var vpRight = Math.round(rect.right + entry.offsetX);
                  var vpBottom = Math.round(rect.bottom + entry.offsetY);
                  if (maxTopOffset > 0 && (vpBottom < -160 || vpTop > (window.innerHeight || 800) + maxTopOffset)) continue;

                  el.setAttribute('data-popup-agent-id', String(idx));
                  var tag = (el.tagName || '').toLowerCase();
                  var role = el.getAttribute('role') || '';
                  var inputType = (el.getAttribute('type') || '').toLowerCase();
                  var aria = (el.getAttribute('aria-label') || '').trim();
                  if (!aria) {
                    var titleAttr = (el.getAttribute('title') || el.getAttribute('data-tooltip') || '').trim();
                    if (titleAttr) aria = titleAttr;
                  }
                  if (!aria) {
                    var childImg = el.querySelector && el.querySelector('img[alt], svg title');
                    if (childImg) {
                      aria = (childImg.getAttribute ? (childImg.getAttribute('alt') || '') : (childImg.textContent || '')).trim();
                    }
                  }
                  var placeholder = (el.getAttribute('placeholder') || '').trim();
                  var name = (el.getAttribute('name') || '').trim();
                  var label = resolveLabel(curDoc, el);
                  var val = (el.value !== undefined && el.value !== null) ? String(el.value) : '';
                  if (inputType === 'password' && val.length > 0) val = '***';
                  if (val.length > 0 && inputType !== 'password') collectEmailsFromText(val);

                  var rawText = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
                  if (tag === 'select') rawText = '';
                  if (rawText.length > 80) rawText = rawText.substring(0, 80);
                  var href = tag === 'a' ? (el.getAttribute('href') || '') : '';
                  if (href.length > 90) href = href.substring(0, 90);

                  var vhNow = window.innerHeight || 800;
                  var vwNow = window.innerWidth || 400;
                  var inViewport = vpBottom > 0 && vpTop < vhNow && vpRight > 0 && vpLeft < vwNow;

                  var item = {
                    i: idx,
                    tag: tag,
                    rect: [vpLeft, vpTop, vpRight, vpBottom],
                    visible: inViewport
                  };
                  if (curDoc.activeElement === el) item.focused = true;
                  if (role) item.role = role;
                  if (inputType) item.type = inputType;
                  if (label) item.label = label;
                  if (rawText) item.text = rawText;
                  if (aria) item.aria = aria.substring(0, 60);
                  if (placeholder) item.placeholder = placeholder.substring(0, 60);
                  if (name) item.name = name.substring(0, 40);
                  if (val) item.value = val.substring(0, 140);
                  if (href) item.href = href;
                  if (el.disabled) item.disabled = true;
                  if (el.readOnly) item.readOnly = true;
                  if (inputType === 'checkbox' || inputType === 'radio') item.checked = !!el.checked;
                  if (entry.frameIdx >= 0) item.frame = entry.frameIdx;
                  if (tag === 'select' && el.options) {
                    var opts = [];
                    for (var o = 0; o < el.options.length && o < 18; o++) {
                      var optText = (el.options[o].text || '').trim();
                      if (optText) opts.push(optText.substring(0, 40));
                    }
                    item.options = opts;
                  }

                  elements.push(item);
                  idx++;
                }
              }
            }

            scanDocs(500, 90);
            if (elements.length < 18) {
              scanDocs(0, 90);
            }

            function collectTextWithShadow(node, chunks, budgetObj) {
              if (!node || budgetObj.len >= 5500) return;
              if (node.nodeType === 3) {
                var val = (node.nodeValue || '').replace(/\s+/g, ' ').trim();
                if (val) {
                  chunks.push(val);
                  budgetObj.len += val.length + 1;
                }
                return;
              }
              if (node.nodeType !== 1) return;
              var tName = (node.tagName || '').toUpperCase();
              if (tName === 'SCRIPT' || tName === 'STYLE' || tName === 'NOSCRIPT') return;
              if (node.shadowRoot) {
                collectTextWithShadow(node.shadowRoot, chunks, budgetObj);
              }
              var children = node.childNodes;
              for (var c = 0; c < children.length && budgetObj.len < 5500; c++) {
                collectTextWithShadow(children[c], chunks, budgetObj);
              }
            }

            var pageTextParts = [];
            for (var d = 0; d < docs.length; d++) {
              var chunks = [];
              if (docs[d].doc.body) {
                collectTextWithShadow(docs[d].doc.body, chunks, { len: 0 });
              }
              var txt = chunks.join(' ').replace(/\s+/g, ' ').trim();
              if (txt) {
                collectEmailsFromText(txt);
                pageTextParts.push(txt);
              }
            }
            var pageText = pageTextParts.join(' | ').substring(0, 5200);

            var scrollY = Math.round(window.scrollY || 0);
            var scrollHeight = Math.round((document.documentElement && document.documentElement.scrollHeight) || 0);
            var vh = Math.round(window.innerHeight || 0);
            var vw = Math.round(window.innerWidth || 0);
            var res = {
              url: window.location.href || '',
              title: document.title || '',
              readyState: document.readyState || '',
              scrollY: scrollY,
              scrollHeight: scrollHeight,
              viewportWidth: vw,
              viewportHeight: vh,
              canScrollDown: (scrollY + vh + 20) < scrollHeight,
              detectedEmails: detectedEmails,
              pageText: pageText,
              elements: elements
            };
            return JSON.stringify(res);
          } catch (e) {
            return JSON.stringify({ error: String(e), url: window.location.href || '', title: document.title || '', elements: [] });
          }
        })();
    """.trimIndent()

    fun buildClickElementScript(index: Int): String = """
        (function() {
          try {
            $FIND_ELEMENT_JS_HELPER
            var hit = __popupFindAgentElement($index);
            if (!hit || !hit.el) return JSON.stringify({ ok: false, error: 'Element [$index] not found in current DOM' });
            var el = hit.el;
            if (el.disabled) return JSON.stringify({ ok: false, error: 'Element [$index] is disabled' });
            el.scrollIntoView({ behavior: 'instant', block: 'center', inline: 'center' });
            el.focus && el.focus();
            var win = hit.win || window;
            ['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click'].forEach(function(evtName) {
              try {
                el.dispatchEvent(new MouseEvent(evtName, { bubbles: true, cancelable: true, view: win }));
              } catch (_) {}
            });
            if (typeof el.click === 'function') {
              el.click();
            }
            var label = (el.innerText || el.getAttribute('aria-label') || el.getAttribute('placeholder') || el.tagName || '')
              .replace(/\s+/g, ' ').trim().substring(0, 60);
            return JSON.stringify({ ok: true, label: label, tag: (el.tagName || '').toLowerCase() });
          } catch (e) {
            return JSON.stringify({ ok: false, error: String(e) });
          }
        })();
    """.trimIndent()

    fun buildTypeElementScript(index: Int, text: String, pressEnter: Boolean): String {
        val quotedText = JSONObject.quote(text)
        return """
            (function() {
              try {
                $FIND_ELEMENT_JS_HELPER
                var hit = __popupFindAgentElement($index);
                if (!hit || !hit.el) return JSON.stringify({ ok: false, error: 'Input [$index] not found in current DOM' });
                var el = hit.el;
                var win = hit.win || window;
                el.scrollIntoView({ behavior: 'instant', block: 'center' });
                el.click && el.click();
                el.focus && el.focus();
                var textVal = $quotedText;
                if (el.isContentEditable) {
                  el.textContent = textVal;
                  el.dispatchEvent(new InputEvent('input', { bubbles: true, data: textVal }));
                } else {
                  var tag = (el.tagName || '').toUpperCase();
                  var proto = tag === 'TEXTAREA' ? win.HTMLTextAreaElement.prototype : win.HTMLInputElement.prototype;
                  var desc = proto ? Object.getOwnPropertyDescriptor(proto, 'value') : null;
                  if (desc && desc.set) {
                    desc.set.call(el, textVal);
                  } else {
                    el.value = textVal;
                  }
                  el.dispatchEvent(new Event('input', { bubbles: true }));
                  el.dispatchEvent(new Event('change', { bubbles: true }));
                }
                if ($pressEnter) {
                  ['keydown', 'keypress', 'keyup'].forEach(function(evtName) {
                    el.dispatchEvent(new KeyboardEvent(evtName, { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true }));
                  });
                  if (el.form) {
                    try {
                      if (typeof el.form.requestSubmit === 'function') el.form.requestSubmit();
                      else el.form.submit();
                    } catch (_) {}
                  }
                }
                return JSON.stringify({ ok: true, typedLength: textVal.length });
              } catch (e) {
                return JSON.stringify({ ok: false, error: String(e) });
              }
            })();
        """.trimIndent()
    }

    fun buildSelectOptionScript(index: Int, optionQuery: String): String {
        val quotedQuery = JSONObject.quote(optionQuery)
        return """
            (function() {
              try {
                $FIND_ELEMENT_JS_HELPER
                var hit = __popupFindAgentElement($index);
                if (!hit || !hit.el) return JSON.stringify({ ok: false, error: 'Select [$index] not found' });
                var el = hit.el;
                if ((el.tagName || '').toUpperCase() !== 'SELECT') {
                  return JSON.stringify({ ok: false, error: 'Element [$index] is not a <select> dropdown' });
                }
                var q = ($quotedQuery || '').trim().toLowerCase();
                var chosenIndex = -1;
                for (var i = 0; i < el.options.length; i++) {
                  var txt = (el.options[i].text || '').trim().toLowerCase();
                  var val = (el.options[i].value || '').trim().toLowerCase();
                  if (txt === q || val === q) { chosenIndex = i; break; }
                }
                if (chosenIndex < 0) {
                  for (var j = 0; j < el.options.length; j++) {
                    var pTxt = (el.options[j].text || '').trim().toLowerCase();
                    var pVal = (el.options[j].value || '').trim().toLowerCase();
                    if (pTxt.indexOf(q) >= 0 || pVal.indexOf(q) >= 0) { chosenIndex = j; break; }
                  }
                }
                if (chosenIndex < 0) {
                  return JSON.stringify({ ok: false, error: 'No option matching "' + $quotedQuery + '"' });
                }
                el.selectedIndex = chosenIndex;
                el.value = el.options[chosenIndex].value;
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
                return JSON.stringify({ ok: true, selected: el.options[chosenIndex].text });
              } catch (e) {
                return JSON.stringify({ ok: false, error: String(e) });
              }
            })();
        """.trimIndent()
    }

    fun buildPressKeyScript(keyName: String): String {
        val normalized = when (keyName.trim().lowercase()) {
            "tab" -> "Tab"
            "escape", "esc" -> "Escape"
            "arrowdown", "down" -> "ArrowDown"
            "arrowup", "up" -> "ArrowUp"
            "backspace" -> "Backspace"
            "space", " " -> " "
            else -> "Enter"
        }
        val keyCode = when (normalized) {
            "Tab" -> 9
            "Escape" -> 27
            "ArrowDown" -> 40
            "ArrowUp" -> 38
            "Backspace" -> 8
            " " -> 32
            else -> 13
        }
        val quotedKey = JSONObject.quote(normalized)
        return """
            (function() {
              try {
                var target = document.activeElement || document.body;
                ['keydown', 'keypress', 'keyup'].forEach(function(evtName) {
                  target.dispatchEvent(new KeyboardEvent(evtName, {
                    key: $quotedKey,
                    code: $quotedKey,
                    keyCode: $keyCode,
                    which: $keyCode,
                    bubbles: true,
                    cancelable: true
                  }));
                });
                if ($quotedKey === 'Enter' && target && target.form) {
                  try {
                    if (typeof target.form.requestSubmit === 'function') target.form.requestSubmit();
                    else target.form.submit();
                  } catch (_) {}
                }
                return JSON.stringify({ ok: true, key: $quotedKey });
              } catch (e) {
                return JSON.stringify({ ok: false, error: String(e) });
              }
            })();
        """.trimIndent()
    }

    fun buildScrollScript(direction: String): String {
        val normalized = direction.trim().lowercase()
        val jsAction = when (normalized) {
            "up" -> "window.scrollBy(0, -Math.round(window.innerHeight * 0.78));"
            "top" -> "window.scrollTo(0, 0);"
            "bottom" -> "window.scrollTo(0, document.body ? document.body.scrollHeight : 99999);"
            else -> "window.scrollBy(0, Math.round(window.innerHeight * 0.78));"
        }
        return """
            (function() {
              try {
                $jsAction
                return JSON.stringify({
                  ok: true,
                  scrollY: Math.round(window.scrollY || 0),
                  scrollHeight: Math.round((document.documentElement && document.documentElement.scrollHeight) || 0)
                });
              } catch (e) {
                return JSON.stringify({ ok: false, error: String(e) });
              }
            })();
        """.trimIndent()
    }
}
