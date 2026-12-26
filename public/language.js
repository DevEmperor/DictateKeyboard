/* Only on the English start page: sends visitors to the page in their language, unless they picked another one. */
(() => {
  // Coming from another page of the site, "English" was meant.
  if (document.referrer.startsWith(`${location.origin}/`)) return;
  const known = [...document.querySelectorAll('link[rel="alternate"]')].map((link) => new URL(link.href).pathname.split("/")[1] || "en");
  let picked;
  try { picked = localStorage.getItem("language"); } catch { /* storage is blocked, the browser's languages decide */ }
  const wanted = [picked, ...navigator.languages].map((tag) => tag?.slice(0, 2).toLowerCase()).find((code) => known.includes(code));
  if (wanted && wanted !== "en") location.replace(`/${wanted}/${location.search}${location.hash}`);
})();
