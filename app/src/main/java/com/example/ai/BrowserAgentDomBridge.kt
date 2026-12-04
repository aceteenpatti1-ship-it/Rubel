package com.example.ai

import org.json.JSONObject

object BrowserAgentDomBridge {

    fun buildObserveDomScript(): String = """
        (function() {
          try {
            var old = document.querySelectorAll('[data-popup-agent-id]');
            for (var k = 0; k < old.length; k++) {
              old[k].removeAttribute('data-popup-agent-id');
            }
            var candidates = document.querySelectorAll(
              'a[href], button, input, textarea, select, [role="button"], [role="link"], [role="textbox"], [role="combobox"], [contenteditable="true"], [onclick], summary'
            );
            var elements = [];
            var idx = 0;
            for (var i = 0; i < candidates.length && elements.length < 55; i++) {
              var el = candidates[i];
              var style = window.getComputedStyle(el);
              if (!style || style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') continue;
              var rect = el.getBoundingClientRect();
              if (rect.width < 4 || rect.height < 4) continue;
              if (rect.bottom < -120 || rect.top > window.innerHeight + 250) continue;

              el.setAttribute('data-popup-agent-id', String(idx));
              var tag = (el.tagName || '').toLowerCase();
              var role = el.getAttribute('role') || '';
              var inputType = (el.getAttribute('type') || '').toLowerCase();
              var aria = (el.getAttribute('aria-label') || '').trim();
              var placeholder = (el.getAttribute('placeholder') || '').trim();
              var name = (el.getAttribute('name') || '').trim();
              var val = (el.value !== undefined && el.value !== null) ? String(el.value) : '';
              if (inputType === 'password' && val.length > 0) val = '***';
              var rawText = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
              if (rawText.length > 70) rawText = rawText.substring(0, 70);
              var href = tag === 'a' ? (el.getAttribute('href') || '') : '';
              if (href.length > 80) href = href.substring(0, 80);

              elements.push({
                i: idx,
                tag: tag,
                role: role,
                type: inputType,
                text: rawText,
                aria: aria,
                placeholder: placeholder,
                name: name,
                value: val.substring(0, 40),
                href: href
              });
              idx++;
            }
            var pageText = (document.body && document.body.innerText) ? document.body.innerText : '';
            pageText = pageText.replace(/\s+/g, ' ').trim().substring(0, 2200);
            return JSON.stringify({
              url: window.location.href || '',
              title: document.title || '',
              scrollY: Math.round(window.scrollY || 0),
              scrollHeight: Math.round((document.documentElement && document.documentElement.scrollHeight) || 0),
              viewportHeight: Math.round(window.innerHeight || 0),
              pageText: pageText,
              elements: elements
            });
          } catch (e) {
            return JSON.stringify({ error: String(e), url: window.location.href || '', title: document.title || '', elements: [] });
          }
        })();
    """.trimIndent()

    fun buildClickElementScript(index: Int): String = """
        (function() {
          try {
            var el = document.querySelector('[data-popup-agent-id="$index"]');
            if (!el) return JSON.stringify({ ok: false, error: 'Element [$index] not found' });
            el.scrollIntoView({ behavior: 'instant', block: 'center', inline: 'center' });
            el.focus && el.focus();
            ['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click'].forEach(function(evtName) {
              try {
                el.dispatchEvent(new MouseEvent(evtName, { bubbles: true, cancelable: true, view: window }));
              } catch(_) {}
            });
            if (typeof el.click === 'function') {
              el.click();
            }
            var label = (el.innerText || el.getAttribute('aria-label') || el.tagName || '').replace(/\s+/g, ' ').trim().substring(0, 50);
            return JSON.stringify({ ok: true, label: label });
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
                var el = document.querySelector('[data-popup-agent-id="$index"]');
                if (!el) return JSON.stringify({ ok: false, error: 'Input [$index] not found' });
                el.scrollIntoView({ behavior: 'instant', block: 'center' });
                el.focus && el.focus();
                var textVal = $quotedText;
                if (el.isContentEditable) {
                  el.textContent = textVal;
                  el.dispatchEvent(new InputEvent('input', { bubbles: true, data: textVal }));
                } else {
                  var tag = (el.tagName || '').toUpperCase();
                  var proto = tag === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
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
                    } catch(_) {}
                  }
                }
                return JSON.stringify({ ok: true });
              } catch (e) {
                return JSON.stringify({ ok: false, error: String(e) });
              }
            })();
        """.trimIndent()
    }

    fun buildScrollScript(direction: String): String {
        val normalized = direction.trim().lowercase()
        val jsAction = when (normalized) {
            "up" -> "window.scrollBy(0, -Math.round(window.innerHeight * 0.75));"
            "top" -> "window.scrollTo(0, 0);"
            "bottom" -> "window.scrollTo(0, document.body ? document.body.scrollHeight : 99999);"
            else -> "window.scrollBy(0, Math.round(window.innerHeight * 0.75));"
        }
        return """
            (function() {
              try {
                $jsAction
                return JSON.stringify({ ok: true, scrollY: Math.round(window.scrollY || 0) });
              } catch (e) {
                return JSON.stringify({ ok: false, error: String(e) });
              }
            })();
        """.trimIndent()
    }
}
