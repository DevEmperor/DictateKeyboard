const calm = matchMedia("(prefers-reduced-motion: reduce)");
document.documentElement.classList.add("js");

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];
const play = (video) => video.play().catch(() => {}); // refused autoplay leaves the poster, which is fine

/* Header: one highlight that glides to the link under the pointer and rests on the section being read. */
{
  const menu = $(".menu");
  let current = null;
  const glide = (link) => {
    menu.classList.toggle("lit", !!link);
    if (!link) return;
    const box = link.getBoundingClientRect();
    menu.style.setProperty("--width", `${box.width}px`);
    menu.style.setProperty("--left", `${box.left - menu.getBoundingClientRect().left}px`);
  };
  menu.addEventListener("pointerover", (event) => glide(event.target.closest("a") ?? current));
  menu.addEventListener("pointerleave", () => glide(current));
  menu.addEventListener("focusin", (event) => glide(event.target.closest("a")));
  menu.addEventListener("focusout", () => glide(current));
  menu.addEventListener("click", (event) => event.target.closest("a") && menu.matches(":popover-open") && menu.hidePopover());

  const links = new Map();
  for (const link of $$("a[href*='#']", menu)) {
    const section = document.getElementById(link.hash.slice(1));
    if (section) links.set(section, link);
  }
  const spy = new IntersectionObserver((entries) => {
    for (const { target, isIntersecting } of entries) {
      if (isIntersecting) current = links.get(target);
      else if (current === links.get(target)) current = null;
    }
    for (const link of links.values()) {
      if (link === current) link.setAttribute("aria-current", "true");
      else link.removeAttribute("aria-current");
    }
    if (!menu.matches(":hover")) glide(current);
  }, { rootMargin: "-45% 0px -54% 0px" });
  for (const section of links.keys()) spy.observe(section);
}

/* The race: two recordings of equal length, kept in step, each with a clock that stops when its message is sent. */
if ($(".race")) {
  const race = $(".race");
  const videos = $$("video", race);
  const lanes = $$(".lane", race).map((lane) => {
    const clock = $(".clock", lane);
    return { lane, clock, bar: $(".track i", lane), from: +clock.dataset.from, to: +clock.dataset.to };
  });
  const longest = Math.max(...lanes.map(({ from, to }) => to - from));
  const button = $(".motion", race);
  const [lead, follow] = videos;
  let wanted = !calm.matches;
  let visible = true;

  const show = () => {
    for (const [i, { lane, clock, bar, from, to }] of lanes.entries()) {
      const seconds = Math.min(Math.max(videos[i].currentTime, from), to) - from;
      const text = race.dataset.seconds.replace("{n}", Math.round(seconds));
      if (clock.textContent !== text) clock.textContent = text;
      bar.style.transform = `scaleX(${seconds / longest})`;
      lane.classList.toggle("sent", videos[i].currentTime >= to);
    }
  };
  const tick = () => {
    if (lead.paused) return;
    if (Math.abs(lead.currentTime - follow.currentTime) > 0.15) follow.currentTime = lead.currentTime;
    show();
    requestAnimationFrame(tick);
  };
  const apply = () => {
    const run = wanted && visible;
    videos.forEach((video) => (run ? play(video) : video.pause()));
    button.textContent = wanted ? button.dataset.pause : button.dataset.play;
  };

  lead.addEventListener("playing", () => requestAnimationFrame(tick));
  button.hidden = false;
  button.addEventListener("click", () => { wanted = !wanted; apply(); });
  new IntersectionObserver(([entry]) => { visible = entry.isIntersecting; apply(); }).observe(race);
  if (calm.matches) {
    // Standing still, the moment that tells the story: one is sent, the other half typed. The clocks keep the results.
    videos.forEach((video) => { video.autoplay = false; video.pause(); video.currentTime = 12.2; });
  }
}

/* The deck: only the clips of the card on top are running. */
if ($(".deck")) {
  const cards = $$(".card");
  const seen = new Set();
  const update = () => {
    // Sticky cards lie on top of each other, so the last one that is well in view covers the others.
    const top = cards.findLast((card) => seen.has(card));
    for (const card of cards) {
      for (const video of $$("video", card)) {
        if (card !== top) video.pause();
        else if (calm.matches) { video.controls = true; video.preload = "metadata"; }
        else if (video.paused) { video.currentTime = 0; play(video); }
      }
    }
  };
  const watch = new IntersectionObserver((entries) => {
    for (const { target, isIntersecting } of entries) {
      const card = target.closest(".card");
      if (isIntersecting) seen.add(card);
      else seen.delete(card);
    }
    update();
  }, { threshold: 0.45 });
  for (const card of cards) watch.observe($(".phone, .watches", card));
}

/* A light that follows the pointer over a card. */
if (!calm.matches) {
  for (const card of $$(".card")) {
    card.addEventListener("pointermove", ({ clientX, clientY, pointerType }) => {
      if (pointerType !== "mouse") return;
      const box = card.getBoundingClientRect();
      card.style.setProperty("--x", `${clientX - box.left}px`);
      card.style.setProperty("--y", `${clientY - box.top}px`);
    });
  }
}

/* Pointing at a feature or a theme is enough to see it. */
for (const [list, wait] of [[".tour", 60], [".shelf", 160]]) {
  let timer;
  $(list)?.addEventListener("pointerover", (event) => {
    clearTimeout(timer);
    const label = event.target.closest("label");
    if (event.pointerType !== "mouse" || !label) return;
    timer = setTimeout(() => { (label.control ?? $("input", label)).checked = true; }, wait);
  });
  $(list)?.addEventListener("pointerleave", () => clearTimeout(timer));
}

/* On a phone the looks are a row to swipe through, and the one in the middle counts. */
if ($(".shelf")) {
  const shelf = $(".shelf");
  const swipes = matchMedia("(max-width: 59.99rem)");
  const centre = () => {
    const label = $("label:has(:checked)", shelf);
    if (swipes.matches) shelf.scrollLeft = label.offsetLeft - (shelf.clientWidth - label.clientWidth) / 2;
  };
  centre();
  swipes.addEventListener("change", centre);
  shelf.addEventListener("scroll", () => {
    if (!swipes.matches) return;
    const middle = shelf.getBoundingClientRect().left + shelf.clientWidth / 2;
    const distance = (label) => { const box = label.getBoundingClientRect(); return Math.abs(box.left + box.width / 2 - middle); };
    const nearest = $$("label", shelf).reduce((a, b) => (distance(b) < distance(a) ? b : a));
    $("input", nearest).checked = true;
  }, { passive: true });
}

/* The provider keyboard says what the key under the pointer can do, in the strip above the keys. */
if ($(".board")) {
  const strip = $(".strip span");
  if (matchMedia("(hover: none)").matches) strip.textContent = strip.dataset.tap;
  const rest = strip.textContent;
  const tell = (event) => {
    const key = event.target.closest(".key");
    $$(".lit").forEach((other) => other !== key && other.classList.remove("lit"));
    key?.classList.add("lit");
    strip.textContent = key ? `${key.textContent.trim()}: ${key.dataset.does}` : rest;
  };
  $(".board").addEventListener("pointerover", tell);
  $(".board").addEventListener("click", tell);
  $(".board").addEventListener("pointerleave", (event) => event.pointerType === "mouse" && tell({ target: document.body }));
}

/* What the listening costs in a month */
if ($("#minutes")) {
  const slider = $("#minutes");
  const { lang } = document.documentElement;
  const money = new Intl.NumberFormat(lang, { style: "currency", currency: "USD" });
  const span = (count, unit) => (count ? new Intl.NumberFormat(lang, { style: "unit", unit, unitDisplay: "long" }).format(count) : "");
  const time = $(".cost output");
  const update = () => {
    const minutes = +slider.value;
    const hours = (minutes * 30) / 60;
    time.textContent = time.dataset.day.replace("{time}", `${span(Math.floor(minutes / 60), "hour")} ${span(minutes % 60, "minute")}`.trim());
    $("#c-groq").textContent = money.format(hours * slider.dataset.groq);
    $("#c-openai").textContent = money.format(hours * slider.dataset.openai);
    slider.style.setProperty("--at", `${((minutes - slider.min) / (slider.max - slider.min)) * 100}%`);
  };
  slider.addEventListener("input", update);
  update();
}

/* A language picked by hand counts for the next visit (public/language.js). */
for (const link of $$(".pick a")) {
  link.addEventListener("click", () => {
    try { localStorage.setItem("language", link.pathname.match(/^\/([a-z]{2}(?:-[a-z0-9]+)?)\//)?.[1] ?? "en"); } catch { /* storage is blocked */ }
  });
}
