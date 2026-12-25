const calm = matchMedia("(prefers-reduced-motion: reduce)");
document.documentElement.classList.add("js");

const play = (video) => video.play().catch(() => {}); // refused autoplay leaves the poster, which is fine

/* The header is part of the blue hero until that has scrolled away. */
{
  const top = document.querySelector(".top");
  new IntersectionObserver(([entry]) => top.classList.toggle("past", !entry.isIntersecting), { rootMargin: "-80px 0px 0px" })
    .observe(document.querySelector(".hero"));
}

/* The race: two recordings of equal length, kept in step, each with a clock that stops when its message is sent. */
{
  const race = document.querySelector(".race");
  const videos = [...race.querySelectorAll("video")];
  const clocks = [...race.querySelectorAll(".clock")].map((el) => ({ el, from: +el.dataset.from, to: +el.dataset.to }));
  const button = race.querySelector(".motion");
  const [lead, follow] = videos;
  let wanted = !calm.matches;
  let visible = true;

  const show = () => {
    for (const [i, { el, from, to }] of clocks.entries()) {
      const seconds = Math.min(Math.max(videos[i].currentTime, from), to) - from;
      const text = `${Math.round(seconds)} s`;
      if (el.textContent !== text) el.textContent = text;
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
    button.textContent = wanted ? "Pause" : "Play";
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

/* The tour: the paragraph in the middle of the screen decides what the phone shows. */
{
  const articles = [...document.querySelectorAll(".tour article")];
  const activate = (article) => {
    for (const other of articles) {
      const video = other.querySelector("video");
      const on = other === article;
      other.classList.toggle("on", on);
      if (!on) video.pause();
      else if (calm.matches) { video.controls = true; video.preload = "metadata"; }
      else if (video.paused) { video.currentTime = 0; play(video); }
    }
  };
  articles[0].classList.add("on");
  // Side by side the text decides; stacked, the phone itself has to be on screen.
  const wide = matchMedia("(min-width: 56rem)");
  const target = (article) => article.querySelector(wide.matches ? ".copy" : ".phone");
  const distance = (article) => {
    const { top, height } = target(article).getBoundingClientRect();
    return Math.abs(top + height / 2 - innerHeight / 2);
  };
  // Asked for the nearest one rather than the one that crossed: a fast scroll can jump over a paragraph.
  const observer = new IntersectionObserver(
    () => activate(articles.reduce((a, b) => (distance(b) < distance(a) ? b : a))),
    { rootMargin: "-50% 0px -50% 0px" },
  );
  const watch = () => {
    observer.disconnect();
    for (const article of articles) observer.observe(target(article));
  };
  wide.addEventListener("change", watch);
  watch();
}

/* The theme picker. */
{
  const look = document.querySelector(".look");
  const picker = look.querySelector(".themes");
  const image = look.querySelector(".keys img");
  const source = (theme) => `/media/theme-${theme}.webp`;
  picker.hidden = false;
  picker.addEventListener("pointerover", (event) => {
    const input = event.target.closest("label")?.querySelector("input");
    if (input) new Image().src = source(input.value);
  });
  picker.addEventListener("change", async ({ target }) => {
    const next = new Image();
    next.src = source(target.value);
    await next.decode().catch(() => {});
    if (!target.checked) return; // someone was faster
    image.src = next.src;
    look.dataset.theme = target.value;
  });
}
