/* ==========================================================================
   Blok Documentation Site Runtime (Zero-Dependency, Subpath-Safe)
   - Persists & syncs `data-blok-theme` ("dark" | "light") with live applets
   - Copy-to-clipboard buttons for code blocks
   - Mobile docs sidebar drawer & mobile top-nav toggle
   - Active on-page TOC builder + scroll-spy
   - Safe single-pass syntax highlighting (Kotlin, HTML/Markup, Bash, JSON)
   ========================================================================== */

(function () {
  "use strict";

  var THEME_STORAGE_KEY = "blok-site-theme";

  function normalizeTheme(value) {
    return value === "light" ? "light" : "dark";
  }

  function getCurrentTheme() {
    var attr = document.documentElement.getAttribute("data-blok-theme");
    if (attr === "light" || attr === "dark") return attr;
    try {
      var saved = window.localStorage.getItem(THEME_STORAGE_KEY);
      if (saved === "light" || saved === "dark") return saved;
    } catch (_) {
      // Ignore storage access errors in restricted contexts.
    }
    return "dark";
  }

  function applyTheme(mode, persist) {
    var next = normalizeTheme(mode);
    document.documentElement.setAttribute("data-blok-theme", next);
    if (persist) {
      try {
        window.localStorage.setItem(THEME_STORAGE_KEY, next);
      } catch (_) {
        // Ignore storage write errors.
      }
    }
    var buttons = document.querySelectorAll("[data-theme-toggle]");
    for (var i = 0; i < buttons.length; i++) {
      var btn = buttons[i];
      var isLight = next === "light";
      btn.setAttribute("aria-pressed", String(isLight));
      btn.setAttribute(
        "aria-label",
        isLight ? "Switch to dark theme" : "Switch to light theme"
      );
      var labelEl = btn.querySelector("[data-theme-label]");
      if (labelEl) {
        labelEl.textContent = isLight ? "Light" : "Dark";
      } else {
        btn.textContent = isLight ? "Light" : "Dark";
      }
    }
  }

  function initThemeToggle() {
    applyTheme(getCurrentTheme(), false);
    var buttons = document.querySelectorAll("[data-theme-toggle]");
    for (var i = 0; i < buttons.length; i++) {
      buttons[i].addEventListener("click", function () {
        var next = getCurrentTheme() === "dark" ? "light" : "dark";
        applyTheme(next, true);
      });
    }
  }

  /* ------------------------------------------------------------------------
     Mobile Navigation & Docs Sidebar Drawer
     ------------------------------------------------------------------------ */
  function initMobileDrawers() {
    var toggleBtn = document.querySelector("[data-nav-toggle]");
    if (!toggleBtn) return;

    var sidebar = document.querySelector(".docs-sidebar");
    var backdrop = document.querySelector(".docs-sidebar-backdrop");
    var mobilePanel = document.querySelector(".mobile-nav-panel");

    if (sidebar && !backdrop) {
      backdrop = document.createElement("div");
      backdrop.className = "docs-sidebar-backdrop";
      backdrop.setAttribute("aria-hidden", "true");
      document.body.appendChild(backdrop);
    }

    function setOpen(open) {
      toggleBtn.setAttribute("aria-expanded", String(open));
      if (sidebar) {
        sidebar.classList.toggle("is-open", open);
        if (backdrop) backdrop.classList.toggle("is-open", open);
      }
      if (mobilePanel) {
        mobilePanel.classList.toggle("is-open", open);
      }
    }

    toggleBtn.addEventListener("click", function () {
      var isOpen = toggleBtn.getAttribute("aria-expanded") === "true";
      setOpen(!isOpen);
    });

    if (backdrop) {
      backdrop.addEventListener("click", function () {
        setOpen(false);
      });
    }

    document.addEventListener("keydown", function (ev) {
      if (ev.key === "Escape") setOpen(false);
    });

    var closeTarget = sidebar || mobilePanel;
    if (closeTarget) {
      closeTarget.addEventListener("click", function (ev) {
        if (ev.target && ev.target.closest && ev.target.closest("a")) {
          setOpen(false);
        }
      });
    }
  }

  /* ------------------------------------------------------------------------
     Copy-to-Clipboard for Code Blocks
     ------------------------------------------------------------------------ */
  function copyText(text) {
    if (navigator.clipboard && typeof navigator.clipboard.writeText === "function") {
      return navigator.clipboard.writeText(text);
    }
    return new Promise(function (resolve, reject) {
      try {
        var ta = document.createElement("textarea");
        ta.value = text;
        ta.setAttribute("readonly", "");
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        document.execCommand("copy");
        document.body.removeChild(ta);
        resolve();
      } catch (err) {
        reject(err);
      }
    });
  }

  function initCopyButtons() {
    var blocks = document.querySelectorAll(".code-block");
    for (var i = 0; i < blocks.length; i++) {
      (function (block) {
        var codeEl = block.querySelector("pre > code");
        if (!codeEl) return;

        var header = block.querySelector(".code-block__header");
        var btn = block.querySelector(".code-copy-btn");

        if (!btn && header) {
          btn = document.createElement("button");
          btn.type = "button";
          btn.className = "code-copy-btn";
          btn.textContent = "Copy";
          header.appendChild(btn);
        }

        if (!btn || btn.getAttribute("data-copy-bound") === "true") return;
        btn.setAttribute("data-copy-bound", "true");

        btn.addEventListener("click", function () {
          var raw = codeEl.getAttribute("data-raw-code") || codeEl.textContent || "";
          copyText(raw).then(
            function () {
              var prev = btn.textContent;
              btn.textContent = "Copied";
              btn.classList.add("is-copied");
              window.setTimeout(function () {
                btn.textContent = prev || "Copy";
                btn.classList.remove("is-copied");
              }, 1700);
            },
            function () {
              btn.textContent = "Failed";
              window.setTimeout(function () {
                btn.textContent = "Copy";
              }, 1700);
            }
          );
        });
      })(blocks[i]);
    }
  }

  /* ------------------------------------------------------------------------
     On-Page Table of Contents & Active Section Scroll-Spy
     ------------------------------------------------------------------------ */
  function slugify(text) {
    return text
      .toLowerCase()
      .replace(/[^a-z0-9\s-]/g, "")
      .trim()
      .replace(/\s+/g, "-");
  }

  function initToc() {
    var prose = document.querySelector(".docs-prose");
    var tocList = document.querySelector(".docs-toc__list");
    if (!prose || !tocList) return;

    var rawHeadings = prose.querySelectorAll("h2, h3");
    var headings = [];
    for (var i = 0; i < rawHeadings.length; i++) {
      var h = rawHeadings[i];
      if (h.closest("[data-blok-applet]")) continue;
      if (!h.id) {
        var base = slugify(h.textContent || "section") || "section";
        var id = base;
        var n = 2;
        while (document.getElementById(id)) {
          id = base + "-" + n++;
        }
        h.id = id;
      }
      headings.push(h);
    }

    if (headings.length === 0) return;

    if (tocList.children.length === 0) {
      var frag = document.createDocumentFragment();
      for (var j = 0; j < headings.length; j++) {
        var heading = headings[j];
        var li = document.createElement("li");
        var a = document.createElement("a");
        a.className = "docs-toc__link";
        a.href = "#" + heading.id;
        a.textContent = heading.textContent || "";
        a.setAttribute("data-level", heading.tagName === "H3" ? "3" : "2");
        li.appendChild(a);
        frag.appendChild(li);
      }
      tocList.appendChild(frag);
    }

    var links = tocList.querySelectorAll(".docs-toc__link");
    var linkById = Object.create(null);
    for (var k = 0; k < links.length; k++) {
      var href = links[k].getAttribute("href") || "";
      if (href.charAt(0) === "#") {
        linkById[href.slice(1)] = links[k];
      }
    }

    function setActive(id) {
      for (var m = 0; m < links.length; m++) {
        links[m].classList.remove("is-active");
      }
      if (id && linkById[id]) {
        linkById[id].classList.add("is-active");
      }
    }

    setActive(headings[0].id);

    if ("IntersectionObserver" in window) {
      var observer = new IntersectionObserver(
        function (entries) {
          for (var e = 0; e < entries.length; e++) {
            if (entries[e].isIntersecting) {
              setActive(entries[e].target.id);
              break;
            }
          }
        },
        {
          rootMargin: "-80px 0px -70% 0px",
          threshold: 0,
        }
      );
      for (var o = 0; o < headings.length; o++) {
        observer.observe(headings[o]);
      }
    }
  }

  /* ------------------------------------------------------------------------
     Lightweight Single-Pass Syntax Highlighter (Kotlin, HTML/Markup, Bash, JSON)
     ------------------------------------------------------------------------ */
  function escapeHtml(str) {
    return str
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;");
  }

  function span(cls, text) {
    return '<span class="' + cls + '">' + escapeHtml(text) + "</span>";
  }

  var KOTLIN_KEYWORDS = new Set([
    "package", "import", "class", "interface", "object", "data", "sealed",
    "enum", "value", "inline", "fun", "val", "var", "override", "private",
    "public", "protected", "internal", "open", "abstract", "companion",
    "by", "return", "if", "else", "when", "for", "while", "in", "is", "as",
    "true", "false", "null", "this", "super", "try", "catch", "finally",
    "throw", "suspend", "operator", "const", "typealias", "expect", "actual",
    "reified", "crossinline", "noinline", "vararg", "init", "constructor", "get", "set"
  ]);

  function highlightKotlin(source) {
    var out = [];
    var re = /(\/\/[^\n]*|\/\*[\s\S]*?\*\/|"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|@[A-Za-z_][A-Za-z0-9_]*|\b0x[0-9A-Fa-f_]+L?\b|\b\d+(?:\.\d+)?[fFdDlL]?\b|\b[A-Za-z_][A-Za-z0-9_]*\b)/g;
    var last = 0;
    var match;
    while ((match = re.exec(source)) !== null) {
      if (match.index > last) {
        out.push(escapeHtml(source.slice(last, match.index)));
      }
      var tok = match[0];
      if (tok.indexOf("//") === 0 || tok.indexOf("/*") === 0) {
        out.push(span("tok-comment", tok));
      } else if (tok.charAt(0) === '"') {
        out.push(span("tok-str", tok));
      } else if (tok.charAt(0) === "@") {
        out.push(span("tok-ann", tok));
      } else if (/^\d/.test(tok)) {
        out.push(span("tok-num", tok));
      } else if (KOTLIN_KEYWORDS.has(tok)) {
        out.push(span("tok-kw", tok));
      } else if (/^[A-Z][A-Za-z0-9_]*$/.test(tok)) {
        out.push(span("tok-type", tok));
      } else {
        var nextChar = source.charAt(re.lastIndex);
        if (nextChar === "(" || nextChar === "<") {
          out.push(span("tok-fn", tok));
        } else {
          out.push(escapeHtml(tok));
        }
      }
      last = re.lastIndex;
    }
    if (last < source.length) {
      out.push(escapeHtml(source.slice(last)));
    }
    return out.join("");
  }

  function highlightHtmlTag(rawTag) {
    var m = rawTag.match(/^(<\/?)([A-Za-z][A-Za-z0-9:-]*)([\s\S]*?)(\/?>)$/);
    if (!m) return escapeHtml(rawTag);
    var open = escapeHtml(m[1]);
    var name = span("tok-tag", m[2]);
    var attrsRaw = m[3];
    var close = escapeHtml(m[4]);
    var attrOut = [];
    var re = /([A-Za-z_:][A-Za-z0-9_.:-]*)(\s*=\s*)("[^"]*"|'[^']*'|[^\s"'=<>`]+)/g;
    var last = 0;
    var am;
    while ((am = re.exec(attrsRaw)) !== null) {
      if (am.index > last) {
        attrOut.push(escapeHtml(attrsRaw.slice(last, am.index)));
      }
      attrOut.push(span("tok-attr", am[1]));
      attrOut.push(escapeHtml(am[2]));
      attrOut.push(span("tok-str", am[3]));
      last = re.lastIndex;
    }
    if (last < attrsRaw.length) {
      attrOut.push(escapeHtml(attrsRaw.slice(last)));
    }
    return open + name + attrOut.join("") + close;
  }

  function highlightHtml(source) {
    var out = [];
    var re = /(<!--[\s\S]*?-->|<\/?[A-Za-z][A-Za-z0-9:-]*(?:\s+[^<>]*)?\/?>|\{\{[^}]+\}\})/g;
    var last = 0;
    var match;
    while ((match = re.exec(source)) !== null) {
      if (match.index > last) {
        out.push(escapeHtml(source.slice(last, match.index)));
      }
      var tok = match[0];
      if (tok.indexOf("<!--") === 0) {
        out.push(span("tok-comment", tok));
      } else if (tok.indexOf("{{") === 0) {
        out.push(span("tok-ann", tok));
      } else {
        out.push(highlightHtmlTag(tok));
      }
      last = re.lastIndex;
    }
    if (last < source.length) {
      out.push(escapeHtml(source.slice(last)));
    }
    return out.join("");
  }

  function highlightShell(source) {
    var lines = source.split("\n");
    return lines
      .map(function (line) {
        var trimmed = line.trim();
        if (trimmed.charAt(0) === "#") {
          return span("tok-comment", line);
        }
        return line.replace(
          /("[^"]*"|'[^']*'|^\s*(?:\$\s*)?[\w./:-]+|\s--?[a-zA-Z0-9-]+)/g,
          function (tok) {
            if (tok.charAt(0) === '"' || tok.charAt(0) === "'") {
              return span("tok-str", tok);
            }
            if (/^\s*--?/.test(tok)) {
              return span("tok-attr", tok);
            }
            return span("tok-fn", tok);
          }
        );
      })
      .join("\n");
  }

  function highlightJson(source) {
    var out = [];
    var re = /("(?:\\.|[^"\\])*")(\s*:)?|\b(true|false|null)\b|-?\b\d+(?:\.\d+)?\b/g;
    var last = 0;
    var match;
    while ((match = re.exec(source)) !== null) {
      if (match.index > last) {
        out.push(escapeHtml(source.slice(last, match.index)));
      }
      if (match[1] !== undefined) {
        if (match[2]) {
          out.push(span("tok-attr", match[1]) + escapeHtml(match[2]));
        } else {
          out.push(span("tok-str", match[1]));
        }
      } else if (match[3] !== undefined) {
        out.push(span("tok-kw", match[3]));
      } else {
        out.push(span("tok-num", match[0]));
      }
      last = re.lastIndex;
    }
    if (last < source.length) {
      out.push(escapeHtml(source.slice(last)));
    }
    return out.join("");
  }

  var TS_KEYWORDS = new Set([
    "import", "export", "from", "default", "const", "let", "var", "function",
    "return", "if", "else", "for", "while", "switch", "case", "break", "continue",
    "type", "interface", "enum", "class", "extends", "implements", "new",
    "async", "await", "try", "catch", "finally", "throw", "typeof", "keyof",
    "as", "in", "of", "true", "false", "null", "undefined", "void", "readonly"
  ]);

  function highlightTypeScript(source) {
    var out = [];
    var re = /(\/\/[^\n]*|\/\*[\s\S]*?\*\/|`(?:\\.|[^`\\])*`|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|\b0x[0-9A-Fa-f_]+\b|\b\d+(?:\.\d+)?\b|\b[A-Za-z_$][A-Za-z0-9_$]*\b)/g;
    var last = 0;
    var match;
    while ((match = re.exec(source)) !== null) {
      if (match.index > last) {
        out.push(escapeHtml(source.slice(last, match.index)));
      }
      var tok = match[0];
      if (tok.indexOf("//") === 0 || tok.indexOf("/*") === 0) {
        out.push(span("tok-comment", tok));
      } else if (tok.charAt(0) === '"' || tok.charAt(0) === "'" || tok.charAt(0) === "`") {
        out.push(span("tok-str", tok));
      } else if (/^\d/.test(tok)) {
        out.push(span("tok-num", tok));
      } else if (TS_KEYWORDS.has(tok)) {
        out.push(span("tok-kw", tok));
      } else if (/^[A-Z][A-Za-z0-9_$]*$/.test(tok)) {
        out.push(span("tok-type", tok));
      } else {
        var nextChar = source.charAt(re.lastIndex);
        if (nextChar === "(" || nextChar === "<") {
          out.push(span("tok-fn", tok));
        } else {
          out.push(escapeHtml(tok));
        }
      }
      last = re.lastIndex;
    }
    if (last < source.length) {
      out.push(escapeHtml(source.slice(last)));
    }
    return out.join("");
  }

  function highlightDiffInner(content, diffLang) {
    if (diffLang === "kotlin" || diffLang === "kt") {
      return highlightKotlin(content);
    }
    if (diffLang === "ts" || diffLang === "tsx" || diffLang === "typescript" || diffLang === "jsx" || diffLang === "js") {
      return highlightTypeScript(content);
    }
    return escapeHtml(content);
  }

  function highlightDiff(source, diffLang) {
    var lines = source.split("\n");
    return lines
      .map(function (line) {
        if (
          line.indexOf("diff --git") === 0 ||
          line.indexOf("index ") === 0 ||
          line.indexOf("+++ ") === 0 ||
          line.indexOf("--- ") === 0
        ) {
          return '<span class="diff-line diff-line--file">' + escapeHtml(line) + "</span>";
        }
        if (line.indexOf("@@") === 0) {
          return '<span class="diff-line diff-line--hunk">' + escapeHtml(line) + "</span>";
        }
        if (line.charAt(0) === "+") {
          return (
            '<span class="diff-line diff-line--add">' +
            '<span class="diff-sign">+</span>' +
            '<span class="diff-code">' + highlightDiffInner(line.slice(1), diffLang) + "</span>" +
            "</span>"
          );
        }
        if (line.charAt(0) === "-") {
          return (
            '<span class="diff-line diff-line--del">' +
            '<span class="diff-sign">-</span>' +
            '<span class="diff-code">' + highlightDiffInner(line.slice(1), diffLang) + "</span>" +
            "</span>"
          );
        }
        var ctxText = line.charAt(0) === " " ? line.slice(1) : line;
        var ctxSign = line.charAt(0) === " " ? " " : "";
        return (
          '<span class="diff-line diff-line--ctx">' +
          '<span class="diff-sign">' + ctxSign + "</span>" +
          '<span class="diff-code">' + highlightDiffInner(ctxText, diffLang) + "</span>" +
          "</span>"
        );
      })
      .join("");
  }

  function initPrTabs() {
    var groups = document.querySelectorAll("[data-pr-tabs]");
    for (var i = 0; i < groups.length; i++) {
      (function (group) {
        if (group.getAttribute("data-pr-tabs-bound") === "true") return;
        group.setAttribute("data-pr-tabs-bound", "true");

        var tabs = Array.prototype.slice.call(group.querySelectorAll('[role="tab"]'));
        if (tabs.length === 0) return;

        function activateTab(targetTab, focusTab) {
          for (var j = 0; j < tabs.length; j++) {
            var tab = tabs[j];
            var selected = tab === targetTab;
            tab.setAttribute("aria-selected", String(selected));
            tab.tabIndex = selected ? 0 : -1;
            var panelId = tab.getAttribute("aria-controls");
            if (panelId) {
              var panel = document.getElementById(panelId);
              if (panel) {
                panel.hidden = !selected;
                panel.style.display = selected ? "" : "none";
              }
            }
          }
          if (focusTab) {
            targetTab.focus();
          }
        }

        var initialTab = tabs.find(function (t) {
          return t.getAttribute("aria-selected") === "true";
        }) || tabs[0];
        activateTab(initialTab, false);

        group.addEventListener("click", function (ev) {
          var clicked = ev.target && ev.target.closest ? ev.target.closest('[role="tab"]') : null;
          if (!clicked || !group.contains(clicked)) return;
          activateTab(clicked, false);
        });

        group.addEventListener("keydown", function (ev) {
          var active = ev.target && ev.target.closest ? ev.target.closest('[role="tab"]') : null;
          if (!active || !group.contains(active)) return;
          var idx = tabs.indexOf(active);
          if (idx === -1) return;
          var nextIdx = null;
          if (ev.key === "ArrowRight") nextIdx = (idx + 1) % tabs.length;
          else if (ev.key === "ArrowLeft") nextIdx = (idx - 1 + tabs.length) % tabs.length;
          else if (ev.key === "Home") nextIdx = 0;
          else if (ev.key === "End") nextIdx = tabs.length - 1;
          if (nextIdx !== null) {
            ev.preventDefault();
            activateTab(tabs[nextIdx], true);
          }
        });
      })(groups[i]);
    }
  }

  function initSyntaxHighlighting() {
    var blocks = document.querySelectorAll("pre > code");
    for (var i = 0; i < blocks.length; i++) {
      var code = blocks[i];
      if (code.getAttribute("data-highlighted") === "true") continue;
      if (code.closest("[data-blok-applet]")) continue;

      var cls = code.className || "";
      var raw = code.textContent || "";
      var diffLang = (code.getAttribute("data-diff-lang") || "").toLowerCase();
      var html = null;

      if (/\blanguage-(kotlin|kt|kts)\b/.test(cls)) {
        html = highlightKotlin(raw);
      } else if (/\blanguage-(ts|tsx|typescript|jsx|js)\b/.test(cls)) {
        html = highlightTypeScript(raw);
      } else if (/\blanguage-diff\b/.test(cls)) {
        html = highlightDiff(raw, diffLang);
      } else if (/\blanguage-(html|xml|markup)\b/.test(cls)) {
        html = highlightHtml(raw);
      } else if (/\blanguage-(bash|sh|shell|zsh)\b/.test(cls)) {
        html = highlightShell(raw);
      } else if (/\blanguage-json\b/.test(cls)) {
        html = highlightJson(raw);
      }

      if (html !== null) {
        code.setAttribute("data-raw-code", raw);
        code.innerHTML = html;
        code.setAttribute("data-highlighted", "true");
      }
    }
  }

  function boot() {
    initThemeToggle();
    initMobileDrawers();
    initCopyButtons();
    initPrTabs();
    initToc();
    initSyntaxHighlighting();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot);
  } else {
    boot();
  }
})();
