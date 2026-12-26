/* Only on the English start page: sends visitors to the page in their language, unless they picked another one. */
(() => {
  // Coming from another page of the site, "English" was meant.
  if (document.referrer.startsWith(`${location.origin}/`)) return;
  const known = [...document.querySelectorAll('link[rel="alternate"]')].map((link) => new URL(link.href).pathname.split("/")[1] || "en");
  let picked;
  try { picked = localStorage.getItem("language"); } catch { /* storage is blocked, the browser's languages decide */ }
  // Spanish outside Spain, French in Canada and Portuguese outside Brazil have pages of their own.
  const page = (tag = "") => {
    const code = tag.toLowerCase();
    if (/^es-(?!es)/.test(code)) return "es-419";
    if (/^pt-(?!br)/.test(code)) return "pt-pt";
    return code === "fr-ca" ? code : code.slice(0, 2);
  };
  const wanted = [picked ?? "", ...navigator.languages].map(page).find((code) => known.includes(code));
  if (wanted && wanted !== "en") location.replace(`/${wanted}/${location.search}${location.hash}`);
})();
