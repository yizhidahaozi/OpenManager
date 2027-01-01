// OpenManager website: language, pickers that swap a screenshot, menu, reveal on scroll and the
// screenshot viewer. No scroll handlers, no animation loops: after load, nothing runs unless you
// tap something or a section comes into view.
(() => {
  const html = document.documentElement;
  // tools/web-build.mjs makes a page per language and writes here the way back to the site's root.
  // Without it (web/index.html opened as it is), this script translates the Spanish page in place.
  const built = "root" in html.dataset;
  const root = html.dataset.root || "";
  html.classList.add("js");
  const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  // Segmented pickers: the pill follows the selected button (set before any language change,
  // which changes the widths, re-measures it).
  const segs = [...document.querySelectorAll(".seg")];
  function placePill(seg) {
    const sel = seg.querySelector('[aria-selected="true"]');
    const pill = seg.querySelector(".pill");
    if (!sel || !pill) return;
    seg.style.setProperty("--x", sel.offsetLeft + "px");
    seg.style.setProperty("--w", sel.offsetWidth + "px");
  }
  const placeAll = () => segs.forEach(placePill);

  const langBtn = document.getElementById("langBtn");
  const langMenu = document.getElementById("langMenu");
  const langItems = [...langMenu.querySelectorAll("[data-lang]")];
  const itemOf = (lang) => langItems.find((i) => i.dataset.lang === lang);
  // The language of the page.
  let current = langItems.find((i) => i.getAttribute("aria-checked") === "true").dataset.lang;

  // Promo video: Spanish for Spanish, English for every other language; portrait on a phone held
  // upright. Only the poster loads with the page: the player is made on the first tap.
  const vid = document.getElementById("vid");
  const vidImg = vid.querySelector("img");
  const vidPlay = vid.querySelector(".play");
  const vidSeg = document.getElementById("vidFmt");
  const vidDl = document.getElementById("vidDl");
  let vidLang = current === "es" ? "es" : "en";
  let vidFmt = matchMedia("(max-width: 600px) and (orientation: portrait)").matches ? "9x16" : "16x9";
  function showVideo() {
    const name = vidLang + "-" + vidFmt;
    const poster = root + "video/poster-" + name + ".webp";
    const tall = vidFmt === "9x16";
    const player = vid.querySelector("video");
    if (player) {
      player.pause();
      player.removeAttribute("src");
      player.load();
      player.remove();
    }
    vid.classList.toggle("tall", tall);
    vidImg.width = tall ? 540 : 1280;
    vidImg.height = tall ? 960 : 720;
    if (vidImg.getAttribute("src") !== poster) vidImg.src = poster;
    vidImg.hidden = false;
    vidPlay.hidden = false;
    vidDl.href = root + "video/OpenManager-promo-" + name + ".mp4";
    for (const b of vidSeg.querySelectorAll("[data-fmt]")) b.setAttribute("aria-selected", String(b.dataset.fmt === vidFmt));
    placePill(vidSeg);
  }
  function videoLang(lang) {
    const l = lang === "es" ? "es" : "en";
    if (l === vidLang) return;
    vidLang = l;
    showVideo();
  }
  vidPlay.addEventListener("click", () => {
    const player = document.createElement("video");
    player.src = vidDl.href;
    player.poster = vidImg.src;
    player.controls = true;
    player.playsInline = true;
    player.preload = "auto";
    vid.append(player);
    vidImg.hidden = true;
    vidPlay.hidden = true;
    player.play().catch(() => {});
    player.focus();
  });
  vidSeg.addEventListener("click", (e) => {
    const b = e.target.closest("[data-fmt]");
    if (!b || b.dataset.fmt === vidFmt) return;
    vidFmt = b.dataset.fmt;
    showVideo();
  });
  vidSeg.addEventListener("keydown", (e) => {
    if (e.key !== "ArrowRight" && e.key !== "ArrowLeft") return;
    const b = [...vidSeg.querySelectorAll("[data-fmt]")].find((x) => x.dataset.fmt !== vidFmt);
    e.preventDefault();
    b.focus();
    b.click();
  });
  showVideo();

  // The language picked in the menu is remembered; the page never changes language by itself.
  const saved = {
    get: () => { try { return localStorage.getItem("om_lang_pick"); } catch (_) { return null; } },
    set: (lang) => { try { localStorage.setItem("om_lang_pick", lang); } catch (_) {} }
  };

  // Only for the page without the build: puts the texts of i18n/<code>.js in place.
  const dicts = {};
  const spots = built ? [] : [...document.querySelectorAll("[data-i18n], [data-i18n-label], [data-i18n-alt], [data-i18n-content]")].flatMap((n) => {
    const { i18n, i18nLabel, i18nAlt, i18nContent } = n.dataset;
    const attr = (key, names) => (key ? names.filter((a) => n.hasAttribute(a)).map((a) => [key, n.getAttribute(a), (t) => n.setAttribute(a, t)]) : []);
    return [
      ...(i18n ? [[i18n, n.innerHTML, (t) => { n.innerHTML = t; }]] : []),
      ...attr(i18nLabel, ["aria-label", "title"]), ...attr(i18nAlt, ["alt"]), ...attr(i18nContent, ["content"])
    ];
  });
  let wanted = null;
  window.omLang = (lang, dict) => {
    dicts[lang] = dict;
    if (wanted === lang) translate(lang);
  };
  function translate(lang) {
    wanted = lang;
    const item = itemOf(lang);
    const dict = dicts[lang];
    if (lang !== "es" && !dict) {
      const script = document.createElement("script");
      script.src = "i18n/" + lang + ".js";
      document.head.append(script);
      return;
    }
    current = lang;
    for (const [key, spanish, put] of spots) put(dict ? dict[key] : spanish);
    html.lang = item.lang;
    html.dir = lang === "ar" ? "rtl" : "ltr";
    langBtn.querySelector(".flag use").setAttribute("href", item.querySelector("use").getAttribute("href"));
    for (const i of langItems) i.setAttribute("aria-checked", String(i === item));
    videoLang(lang);
    showAppIn(html.lang);
    placeAll();
  }
  // True when the page changed here; false when the link has to be followed.
  function pickLang(lang) {
    saved.set(lang);
    if (!built) translate(lang);
    return !built;
  }

  // A visitor who reads another language is offered that page, and decides: [text, close].
  const offers = {
    es: ["Ver esta página en español", "Cerrar"], en: ["View this page in English", "Close"],
    zh: ["查看本页的简体中文版", "关闭"], ru: ["Открыть эту страницу на русском", "Закрыть"],
    pt: ["Ver esta página em português", "Fechar"], id: ["Lihat halaman ini dalam bahasa Indonesia", "Tutup"],
    vi: ["Xem trang này bằng tiếng Việt", "Đóng"], fr: ["Voir cette page en français", "Fermer"],
    de: ["Diese Seite auf Deutsch ansehen", "Schließen"], it: ["Vedi questa pagina in italiano", "Chiudi"],
    ja: ["このページを日本語で表示", "閉じる"], ko: ["이 페이지를 한국어로 보기", "닫기"],
    tr: ["Bu sayfayı Türkçe görüntüle", "Kapat"], pl: ["Zobacz tę stronę po polsku", "Zamknij"],
    uk: ["Переглянути цю сторінку українською", "Закрити"], ar: ["عرض هذه الصفحة بالعربية", "إغلاق"]
  };
  function offerLang(lang) {
    const item = itemOf(lang);
    const bar = document.createElement("div");
    bar.className = "offer";
    bar.lang = item.lang;
    bar.dir = lang === "ar" ? "rtl" : "ltr";
    const link = document.createElement("a");
    link.href = item.href;
    link.hreflang = item.lang;
    link.textContent = offers[lang][0];
    link.addEventListener("click", (e) => {
      if (pickLang(lang)) e.preventDefault();
      bar.remove();
    });
    const close = document.createElement("button");
    close.type = "button";
    close.setAttribute("aria-label", offers[lang][1]);
    close.textContent = "×";
    close.addEventListener("click", () => { saved.set(current); bar.remove(); });
    bar.append(link, close);
    document.body.append(bar);
  }
  // Android's old code for Indonesian is "in".
  const reads = (navigator.languages || [navigator.language || ""]).map((l) => l.toLowerCase().split("-")[0].replace(/^in$/, "id"));

  // Language menu: flag button, fades in; closes on a choice, outside tap or Escape; arrows move.
  const langOpen = () => langMenu.classList.contains("open");
  function openLang(open) {
    langMenu.classList.toggle("open", open);
    langBtn.setAttribute("aria-expanded", String(open));
    for (const i of langItems) i.tabIndex = open ? 0 : -1;
    if (open) (langItems.find((i) => i.getAttribute("aria-checked") === "true") || langItems[0]).focus();
  }
  langBtn.addEventListener("click", () => openLang(!langOpen()));
  langMenu.addEventListener("click", (e) => {
    const item = e.target.closest("[data-lang]");
    if (!item) return;
    if (!pickLang(item.dataset.lang)) return;
    e.preventDefault();
    openLang(false);
    langBtn.focus();
  });
  langMenu.addEventListener("keydown", (e) => {
    // The choices are links, but a menu also answers to the space bar.
    if (e.key === " " && document.activeElement.dataset.lang) {
      e.preventDefault();
      document.activeElement.click();
      return;
    }
    const i = langItems.indexOf(document.activeElement);
    // Two columns: up and down move by a row, left and right by one (mirrored right to left).
    const step = { ArrowDown: 2, ArrowUp: -2, ArrowRight: 1, ArrowLeft: -1 }[e.key];
    if (step) {
      e.preventDefault();
      const n = langItems.length;
      const by = html.dir === "rtl" && Math.abs(step) === 1 ? -step : step;
      langItems[(i + by + n) % n].focus();
    }
  });

  // Mobile menu: the hamburger turns into an X and the links slide down.
  const menu = document.getElementById("menu");
  const links = document.getElementById("links");
  function openMenu(open) {
    links.classList.toggle("open", open);
    menu.setAttribute("aria-expanded", String(open));
  }
  menu.addEventListener("click", () => openMenu(!links.classList.contains("open")));
  links.addEventListener("click", (e) => { if (e.target.closest("a")) openMenu(false); });

  document.addEventListener("click", (e) => {
    if (langOpen() && !e.target.closest(".langpick")) openLang(false);
    if (links.classList.contains("open") && !e.target.closest(".nav")) openMenu(false);
  });
  document.addEventListener("keydown", (e) => {
    if (e.key !== "Escape") return;
    if (langOpen()) { openLang(false); langBtn.focus(); }
    if (links.classList.contains("open")) { openMenu(false); menu.focus(); }
  });

  // Swap a phone screenshot without a blank or a stutter: load and decode the new one first,
  // fade it in over the old one, then put it in place.
  const hd = (src) => src.replace("screenshots/", "screenshots/hd/");
  const srcset = (src) => `${src} 540w, ${hd(src)} 1080w`;
  function setShot(img, src, sizes) {
    img.sizes = sizes;
    img.srcset = srcset(src);
    img.src = src;
  }
  function swapShot(img, src) {
    if (img.getAttribute("src") === src) return;
    const token = (img._swap = (img._swap || 0) + 1);
    const next = new Image();
    setShot(next, src, img.sizes);
    (next.decode ? next.decode() : Promise.resolve()).catch(() => {}).then(() => {
      if (img._swap !== token) return;
      if (reduceMotion) { setShot(img, src, img.sizes); return; }
      for (const old of img.parentNode.querySelectorAll(".shot-top")) old.remove();
      next.className = "shot-top";
      next.alt = "";
      img.parentNode.appendChild(next);
      void next.offsetWidth;
      next.classList.add("on");
      setTimeout(() => {
        if (img._swap !== token) return;
        setShot(img, src, img.sizes);
        const done = () => { if (img._swap === token) next.remove(); };
        (img.decode ? img.decode() : Promise.resolve()).then(done, done);
      }, 170);
    });
  }
  // Screenshots behind a picker are fetched when it comes near, so a tap shows them at once.
  const prefetched = new Set();
  function prefetch(group) {
    for (const b of group.querySelectorAll("[data-src]")) {
      if (prefetched.has(b.dataset.src)) continue;
      prefetched.add(b.dataset.src);
      setShot(new Image(), b.dataset.src, document.getElementById(group.dataset.target).sizes);
    }
  }

  // Pickers (segments and Material 3 swatches) that share a target act as one group.
  const pickers = [...document.querySelectorAll("[data-target]")];
  for (const group of pickers) {
    group.addEventListener("click", (e) => {
      const button = e.target.closest("button[data-src]");
      if (!button) return;
      const target = group.dataset.target;
      swapShot(document.getElementById(target), button.dataset.src);
      for (const g of pickers) {
        if (g.dataset.target !== target) continue;
        for (const b of g.querySelectorAll("button[data-src]")) b.setAttribute("aria-selected", String(b === button));
        if (g.classList.contains("seg")) placePill(g);
      }
      if (group.classList.contains("seg")) button.scrollIntoView({ block: "nearest", inline: "nearest", behavior: reduceMotion ? "auto" : "smooth" });
    });
    // Arrow keys move between the choices of a picker.
    group.addEventListener("keydown", (e) => {
      if (e.key !== "ArrowRight" && e.key !== "ArrowLeft") return;
      const buttons = [...group.querySelectorAll("button[data-src]")];
      const i = buttons.indexOf(document.activeElement);
      if (i < 0) return;
      e.preventDefault();
      const n = buttons.length;
      const b = buttons[(i + (e.key === "ArrowRight" ? 1 : n - 1)) % n];
      b.focus();
      b.click();
    });
    group.addEventListener("pointerenter", () => prefetch(group), { once: true });
    group.addEventListener("focusin", () => prefetch(group), { once: true });
  }

  // The app screenshot in the Languages section follows the page's language (without scrolling).
  const langBar = document.querySelector(".langbar");
  function showAppIn(code) {
    const button = langBar && langBar.querySelector(`button[lang="${code}"]`);
    if (!button || button.getAttribute("aria-selected") === "true") return;
    swapShot(document.getElementById(langBar.dataset.target), button.dataset.src);
    for (const b of langBar.querySelectorAll("button[data-src]")) b.setAttribute("aria-selected", String(b === button));
    placePill(langBar);
  }

  // ?lang=fr, or the language picked before: only the page without the build follows them here (the
  // built Spanish page has its own small script, which runs before anything is painted).
  let asked = null;
  if (!built) {
    try { asked = new URLSearchParams(location.search).get("lang"); } catch (_) {}
    if (!itemOf(asked)) asked = saved.get();
    if (itemOf(asked) && asked !== current) translate(asked);
    else asked = null;
  }
  if (!asked) {
    const pick = saved.get();
    const best = itemOf(pick) ? pick : reads.includes(current) ? current : reads.find(itemOf) || "en";
    if (best !== current) offerLang(best);
  }

  // The pill is placed without animating the first time, then it slides.
  placeAll();
  requestAnimationFrame(() => segs.forEach((s) => s.classList.add("ready")));
  if (window.ResizeObserver) {
    const ro = new ResizeObserver(placeAll);
    segs.forEach((s) => ro.observe(s));
  } else {
    window.addEventListener("resize", placeAll);
  }
  if (document.fonts && document.fonts.ready) document.fonts.ready.then(placeAll);

  // Reveal below the fold: what is on screen at load is never hidden (no flash, no LCP cost).
  const reveal = [...document.querySelectorAll(".rv")];
  if ("IntersectionObserver" in window && !reduceMotion) {
    const io = new IntersectionObserver((entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        entry.target.classList.add("in");
        io.unobserve(entry.target);
      }
    }, { rootMargin: "0px 0px -8% 0px" });
    // Cards and strip screenshots of one row come in one after another (40 ms apart).
    for (const parent of new Set(reveal.map((n) => n.parentNode))) {
      let i = 0;
      for (const n of parent.children) if (n.classList.contains("rv")) n.style.setProperty("--d", Math.min(i++ % 4, 3) * 40 + "ms");
    }
    for (const n of reveal) {
      if (n.getBoundingClientRect().top < window.innerHeight) n.classList.add("in");
      else io.observe(n);
    }
    // Fetch the pickers' screenshots when their section comes near.
    const near = new IntersectionObserver((entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        prefetch(entry.target);
        near.unobserve(entry.target);
      }
    }, { rootMargin: "200px 0px" });
    pickers.forEach((p) => near.observe(p));
  } else {
    reveal.forEach((n) => n.classList.add("in"));
  }

  // Arrows for the screenshot strips on computers (shown only with a mouse).
  for (const ctl of document.querySelectorAll(".strip-ctl")) {
    const strip = document.getElementById(ctl.dataset.strip);
    ctl.addEventListener("click", (e) => {
      const b = e.target.closest("button[data-dir]");
      if (!b || !strip) return;
      // Right to left, "next" is further left.
      const dir = Number(b.dataset.dir) * (getComputedStyle(strip).direction === "rtl" ? -1 : 1);
      strip.scrollBy({ left: dir * strip.clientWidth * 0.8, behavior: reduceMotion ? "auto" : "smooth" });
    });
  }

  // Tap a screenshot to see it large.
  const viewer = document.getElementById("viewer");
  if (viewer && viewer.showModal) {
    const big = viewer.querySelector("img");
    const shots = ".strip img, .phone img, .shot img";
    // From the keyboard too: every screenshot is a button named by its description.
    for (const img of document.querySelectorAll(shots)) {
      img.tabIndex = 0;
      img.setAttribute("role", "button");
      img.addEventListener("keydown", (e) => {
        if (e.key !== "Enter" && e.key !== " ") return;
        e.preventDefault();
        img.click();
      });
    }
    document.addEventListener("click", (e) => {
      const img = e.target.closest(shots);
      if (!img) return;
      big.src = hd(img.getAttribute("src"));
      big.alt = img.alt;
      viewer.showModal();
    });
    viewer.addEventListener("click", () => viewer.close());
  }

  // Latest version and APK size: the deploy writes them into the page; a newer release published
  // since then is picked up from the GitHub API (cached for an hour), never an older cached one.
  const ver = document.getElementById("ver");
  const apkSize = document.getElementById("apkSize");
  const parts = (v) => v.replace(/^v/i, "").split(".").map((n) => parseInt(n, 10) || 0);
  const newer = (a, b) => {
    const x = parts(a), y = parts(b);
    for (let i = 0; i < Math.max(x.length, y.length); i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) > (y[i] || 0);
    return false;
  };
  const showRelease = (r) => {
    if (!r || !r.v || !newer(r.v, ver.textContent)) return;
    ver.textContent = r.v;
    if (r.mb && apkSize) apkSize.textContent = "~" + r.mb + " MB";
  };
  try {
    const cached = JSON.parse(localStorage.getItem("om_release") || "null");
    if (cached && Date.now() - cached.t < 3600000) {
      showRelease(cached);
    } else {
      fetch("https://api.github.com/repos/yizhidahaozi/OpenManager/releases/latest")
        .then((r) => (r.ok ? r.json() : null))
        .then((j) => {
          if (!j || !j.tag_name) return;
          const apk = (j.assets || []).find((a) => /-release\.apk$/i.test(a.name));
          const r = { v: j.tag_name, mb: apk ? Math.round(apk.size / 1e6) : 0, t: Date.now() };
          localStorage.setItem("om_release", JSON.stringify(r));
          showRelease(r);
        })
        .catch(() => {});
    }
  } catch (_) {}
})();
