import { expect, test } from "@playwright/test";
import { addFromDetail, adminLogin, resetCart } from "./helpers";

test.beforeEach(async ({ page }) => resetCart(page));

test("úvodní stránka se otevře se všemi sekcemi", async ({ page }) => {
  await page.goto("/");
  await expect(page).toHaveTitle(/Figulíci/);
  await expect(page.getByRole("heading", { level: 1 })).toContainText("Malí kamarádi");
  await expect(page.getByRole("link", { name: "Vybrat Figulíka" }).first()).toBeVisible();
  await expect(page.getByRole("heading", { name: "Oblíbení Figulíci" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Výhodné balíčky" })).toBeVisible();
  await expect(page.getByTestId("product-card").first()).toBeVisible();
  await expect(page.getByText("Dva Figulíci")).toBeVisible();
  // Organization structured data without invented reviews or ratings.
  const ld = await page.locator('script[type="application/ld+json"]').allTextContents();
  expect(ld.join(" ")).toContain('"Organization"');
  expect(ld.join(" ")).not.toMatch(/aggregateRating|review/i);
});

test("procházení katalogu, filtrování a vyhledávání", async ({ page }) => {
  await page.goto("/figulici");
  await expect(page.getByTestId("result-count")).toHaveText("8 Figulíků");
  await page.locator("#cat-true").selectOption("opicky");
  await expect(page).toHaveURL(/category=opicky/);
  await expect(page.getByTestId("result-count")).toHaveText("2 Figulíci");
  await page.goto("/figulici?sort=price_asc");
  const first = page.getByTestId("product-card").first();
  await expect(first).toContainText("Sběratelská kartička");
  await page.goto("/figulici?q=drak");
  await expect(page.getByTestId("product-card")).toHaveCount(1);
  await expect(page.getByTestId("product-card")).toContainText("Drako");
  await page.goto("/kategorie/dinosauri");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Dinosauři");
});

test("detail produktu – varianta, množství, upsell a přidání do košíku", async ({ page }) => {
  await page.goto("/figulici/bubu-kouzelna-opicka");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Bubu – kouzelná opička");
  await expect(page.getByText("Ukázkový produkt – bude nahrazen skutečným sortimentem")).toBeVisible();
  await page.getByRole("radio", { name: "Hnědá" }).click();
  await expect(page.getByText("Barva: Hnědá")).toBeVisible();
  await page.getByRole("button", { name: "Přidat kus" }).click();
  const upsell = page.getByTestId("upsell-card").getByRole("checkbox");
  await expect(upsell).not.toBeChecked(); // never pre-selected
  await upsell.check();
  await page.getByTestId("add-to-order").click();
  const drawer = page.getByTestId("cart-drawer");
  await expect(drawer).toBeVisible();
  await expect(drawer.getByTestId("cart-line")).toHaveCount(2); // 2× Bubu + upsell (347 Kč < 399 Kč → no gift yet)
  await expect(drawer).toContainText("Hnědá");
  await expect(drawer).toContainText("Zvýhodněný doplněk");
  await expect(drawer.getByTestId("items-total")).toHaveText("347 Kč");
  await expect(drawer.getByTestId("gift-progress")).toContainText("Do dárku zdarma ti zbývá 52 Kč");
  // Structured data: Product with real availability, no ratings.
  const ld = await page.locator('script[type="application/ld+json"]').allTextContents();
  expect(ld.join(" ")).toContain("https://schema.org/MadeToOrder");
  expect(ld.join(" ")).toContain('"BreadcrumbList"');
});

test("košík – změna množství, dárek zdarma a odebrání produktu", async ({ page }) => {
  await addFromDetail(page, "zelu-zelena-opicka");
  await page.goto("/kosik");
  await expect(page.getByTestId("cart-line")).toHaveCount(1);
  await expect(page.getByTestId("gift-progress")).toContainText("zbývá 220 Kč");
  await page.getByRole("button", { name: "Přidat kus" }).click();
  await page.getByRole("button", { name: "Přidat kus" }).click();
  await expect(page.getByTestId("items-total")).toHaveText("537 Kč");
  await expect(page.getByTestId("gift-progress")).toContainText("Získáváš dárek zdarma!");
  await expect(page.getByTestId("cart-line")).toHaveCount(2);
  await page.reload(); // cart survives reload (localStorage)
  await expect(page.getByTestId("items-total")).toHaveText("537 Kč");
  await page.getByRole("button", { name: /Odebrat Zelu/ }).click();
  await expect(page.getByText("Košík je zatím prázdný")).toBeVisible();
});

test("sestavení balíčku – cena ze serveru včetně příplatku", async ({ page }) => {
  await page.goto("/balicky");
  const bundle = page.getByTestId("bundle-balicek-3");
  const picks = bundle.getByTestId("bundle-pick");
  await picks.nth(0).click(); // Bubu (bez příplatku)
  await picks.nth(1).click(); // Axi (bez příplatku)
  await picks.nth(4).click(); // Rexi (+20 Kč)
  await expect(bundle.getByTestId("bundle-price")).toHaveText("399 Kč");
  await expect(bundle).toContainText("ušetříš 78 Kč");
  await bundle.getByTestId("bundle-add").click();
  const drawer = page.getByTestId("cart-drawer");
  await expect(drawer).toContainText("Balíček 3 Figulíků");
  await expect(drawer).toContainText("příplatek 20 Kč");
  await expect(drawer.getByTestId("items-total")).toHaveText("399 Kč");
});

test("nedostupný produkt nelze objednat", async ({ page, request }) => {
  const rexi = await (await request.get("/api/products/rexi-dinosaurus")).json();
  const orange = rexi.variants.find((v: { color_name: string }) => v.color_name === "Oranžová");
  expect(orange.availability).toBe("unavailable");
  // Written before the page's own scripts run, so a late hydration of the
  // previous page cannot overwrite it.
  await page.addInitScript(
    ([pid, vid]) =>
      window.localStorage.setItem(
        "figulici.cart.v1",
        JSON.stringify({ v: 1, lines: [{ type: "product", id: `p:${pid}:${vid}`, product_id: pid, variant_id: vid, quantity: 1 }] }),
      ),
    [rexi.id, orange.id] as const,
  );
  await page.goto("/kosik");
  await expect(page.getByText("Zvolená varianta je momentálně nedostupná.")).toBeVisible();
  await expect(page.getByTestId("go-checkout")).toHaveAttribute("aria-disabled", "true");
  // The API refuses it as well.
  const res = await request.post("/api/orders", {
    data: {
      mode: "order",
      lines: [{ type: "product", id: "x", product_id: rexi.id, variant_id: orange.id, quantity: 1 }],
      customer: { first_name: "A", last_name: "B", email: "a@example.com" },
      delivery_method: "personal",
      payment_method: "cash_on_handover",
      accept_terms: true,
    },
  });
  expect(res.status()).toBe(409);
  // Unavailable variant swatch is disabled on the product page.
  await page.goto("/figulici/rexi-dinosaurus");
  await expect(page.getByRole("radio", { name: "Oranžová – nedostupné" })).toBeDisabled();
});

test("všechny stránky jsou dostupné", async ({ page }) => {
  for (const path of [
    "/jak-to-funguje",
    "/o-nas",
    "/kontakt",
    "/faq",
    "/obchodni-podminky",
    "/ochrana-osobnich-udaju",
    "/reklamace-a-vraceni",
    "/doprava-a-platba",
    "/pribehy",
    "/pribehy/bubu",
    "/kategorie/opicky",
    "/sitemap.xml",
    "/robots.txt",
  ]) {
    const res = await page.goto(path);
    expect(res?.status(), path).toBe(200);
  }
  await page.goto("/obchodni-podminky");
  await expect(page.getByText("PRACOVNÍ ŠABLONA")).toBeVisible();
  const missing = await page.goto("/figulici/neexistuje");
  expect(missing?.status()).toBe(404);
});

test("právní texty a O nás se vyplňují v administraci", async ({ page }) => {
  await page.goto("/obchodni-podminky");
  await expect(page.getByText("[DOPLNIT: datum účinnosti]")).toBeVisible();

  await adminLogin(page);
  await page.goto("/admin/nastaveni");
  await page.getByLabel("Účinné od").fill("1. 1. 2027");
  await page.getByLabel("Prodávající").selectOption("no");
  await page.getByLabel("Příběh značky").fill("Figulíky tiskneme doma v Praze.\n\nDruhý odstavec.");
  await page.getByRole("button", { name: "Uložit" }).last().click();
  await expect(page.getByText("Nastavení uloženo")).toBeVisible();

  await page.goto("/obchodni-podminky");
  await expect(page.getByText("Účinné od: 1. 1. 2027")).toBeVisible();
  await expect(page.getByText("Prodávající není plátcem DPH.")).toBeVisible();
  await expect(page.getByText("[DOPLNIT: datum účinnosti]")).toHaveCount(0);
  await page.goto("/o-nas");
  await expect(page.getByText("Figulíky tiskneme doma v Praze.")).toBeVisible();
  await expect(page.getByText("Druhý odstavec.")).toBeVisible();
});
