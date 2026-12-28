(() => {
  const grid = document.getElementById("apps-grid");
  const meta = document.getElementById("catalog-meta");
  const stats = document.getElementById("store-stats");
  const searchInput = document.getElementById("search-input");
  const chips = document.querySelectorAll("#category-chips .chip");
  const themeBtn = document.getElementById("theme-toggle");

  let allApps = [];
  let activeCategory = "ALL";

  themeBtn.addEventListener("click", () => {
    const html = document.documentElement;
    const next = html.getAttribute("data-theme") === "dark" ? "light" : "dark";
    html.setAttribute("data-theme", next);
    themeBtn.textContent = next === "dark" ? "مظهر نهاري" : "مظهر داكن";
  });

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "";
    const mb = bytes / (1024 * 1024);
    return mb >= 1 ? `${mb.toFixed(2)} MB` : `${Math.round(bytes / 1024)} KB`;
  }

  function escapeHtml(str) {
    return String(str || "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function renderApps() {
    const q = (searchInput.value || "").trim().toLowerCase();
    const list = allApps.filter((app) => {
      const catOk = activeCategory === "ALL" || (app.category || "").toLowerCase() === activeCategory;
      const hay = `${app.nameAr || ""} ${app.nameEn || ""} ${app.taglineAr || ""} ${app.developer || ""} ${app.packageName || ""}`.toLowerCase();
      return catOk && (!q || hay.includes(q));
    });

    if (!list.length) {
      grid.innerHTML = `<div class="info-card">لا توجد تطبيقات تطابق بحثك حالياً.</div>`;
      return;
    }

    grid.innerHTML = list.map((app) => {
      const rel = app.latestRelease || {};
      const badge = app.trustTier === "OFFICIAL_MORYJIN" ? "رسمي · موري" : "مجتمع موثّق";
      const desktopBtns = (app.desktopAssets || []).map((d) =>
        `<a class="btn btn-secondary" href="${escapeHtml(d.downloadUrl)}">${escapeHtml(d.labelAr || d.platform)} (${formatBytes(d.sizeBytes)})</a>`
      ).join("");

      return `
        <article class="app-card">
          <div class="pill-row">
            <span class="pill official">${escapeHtml(badge)}</span>
            <span class="pill">v${escapeHtml(rel.versionName || "")}</span>
            <span class="pill">${formatBytes(rel.apkSizeBytes)}</span>
          </div>
          <div class="app-head">
            <img class="app-icon" src="${escapeHtml(app.iconUrl)}" alt="${escapeHtml(app.nameAr || app.nameEn)}" loading="lazy" />
            <div>
              <h3 class="app-title">${escapeHtml(app.nameAr || app.nameEn)}</h3>
              <p class="app-sub">${escapeHtml(app.developer || "")} · <code>${escapeHtml(app.packageName || "")}</code></p>
            </div>
          </div>
          <p class="app-desc">${escapeHtml(app.taglineAr || app.taglineEn || "")}</p>
          ${rel.apkSha256 ? `
            <div class="hash-line">
              <span>SHA-256: ${escapeHtml(rel.apkSha256.slice(0, 22))}…</span>
              <button class="copy-btn" type="button" data-sha="${escapeHtml(rel.apkSha256)}">نسخ</button>
            </div>
          ` : ""}
          <div class="card-actions">
            <a class="btn btn-primary" href="${escapeHtml(rel.apkUrl)}">تحميل APK</a>
            <a class="btn btn-secondary" href="${escapeHtml(app.repoUrl)}" target="_blank" rel="noopener">الكود المصدري</a>
            ${desktopBtns}
          </div>
        </article>
      `;
    }).join("");

    grid.querySelectorAll(".copy-btn").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const sha = btn.getAttribute("data-sha");
        try {
          await navigator.clipboard.writeText(sha);
          btn.textContent = "تم النسخ";
          setTimeout(() => (btn.textContent = "نسخ"), 1600);
        } catch {
          btn.textContent = "تعذر";
        }
      });
    });
  }

  chips.forEach((chip) => {
    chip.addEventListener("click", () => {
      chips.forEach((c) => c.classList.remove("active"));
      chip.classList.add("active");
      activeCategory = chip.getAttribute("data-cat") || "ALL";
      renderApps();
    });
  });

  searchInput.addEventListener("input", renderApps);

  async function loadCatalog() {
    const candidates = ["registry/mori-repo.json", "../registry/mori-repo.json"];
    for (const url of candidates) {
      try {
        const res = await fetch(url, { cache: "no-cache" });
        if (!res.ok) continue;
        const doc = await res.json();
        allApps = doc.apps || [];
        meta.innerHTML = `يعرض <strong>${allApps.length}</strong> تطبيقات موثّقة من <code>${escapeHtml(doc.repoId)}</code> · آخر تحديث: ${escapeHtml(doc.updatedAt || "")}`;
        stats.innerHTML = `
          <div class="stat-card"><strong>${allApps.length}</strong><span>تطبيقات في الفهرس الرسمي</span></div>
          <div class="stat-card"><strong>100%</strong><span>تحقق SHA-256 وHTTPS فقط</span></div>
          <div class="stat-card"><strong>0% AI</strong><span>بلا إعلانات ولا تتبع ولا حسابات</span></div>
          <div class="stat-card"><strong>مفتوح</strong><span>يدعم Mori Repo JSON وGitHub</span></div>
        `;
        renderApps();
        return;
      } catch {
        // try next fallback path
      }
    }
    meta.textContent = "تعذر تحميل ملف الفهرس حالياً.";
  }

  loadCatalog();
})();
