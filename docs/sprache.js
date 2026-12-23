// Sprache: ?lang=en, sonst die zuletzt gewählte, sonst die des Browsers. Ohne JavaScript bleibt die Seite deutsch.
(function () {
  var root = document.documentElement, saved = null;
  try { saved = localStorage.getItem("lang"); } catch (e) {}
  function set(lang) {
    root.dataset.lang = lang; root.lang = lang;
    document.querySelectorAll("img[data-alt-en]").forEach(function (i) {
      if (!i.dataset.altDe) i.dataset.altDe = i.alt;
      i.alt = lang === "en" ? i.dataset.altEn : i.dataset.altDe;
      i.src = i.getAttribute("src").replace(/img\/(de|en)\//, "img/" + lang + "/");
    });
    document.querySelectorAll("[data-set]").forEach(function (b) { b.setAttribute("aria-pressed", String(b.dataset.set === lang)); });
    if (root.dataset.titleEn) document.title = lang === "en" ? root.dataset.titleEn : root.dataset.titleDe;
  }
  var wanted = new URLSearchParams(location.search).get("lang") || saved || ((navigator.language || "de").toLowerCase().indexOf("de") === 0 ? "de" : "en");
  set(wanted === "en" ? "en" : "de");
  document.querySelectorAll("[data-set]").forEach(function (b) {
    b.addEventListener("click", function () { set(b.dataset.set); try { localStorage.setItem("lang", b.dataset.set); } catch (e) {} });
  });
})();
