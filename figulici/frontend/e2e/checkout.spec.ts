import { expect, test } from "@playwright/test";
import { addFromDetail, adminLogin, fillCustomer, resetCart } from "./helpers";

test.beforeEach(async ({ page }) => resetCart(page));

test("neplatné údaje ve formuláři zobrazí chyby", async ({ page }) => {
  await addFromDetail(page, "axi-axolotl");
  await page.goto("/objednavka");
  await page.getByLabel("E-mail *").fill("neni-email");
  await page.getByTestId("submit-order").click();
  await expect(page.getByText("Vyplň prosím jméno.")).toBeVisible();
  await expect(page.getByText("Zadej platný e-mail.")).toBeVisible();
  await expect(page.getByText("Pro závaznou objednávku je nutné souhlasit")).toBeVisible();
  await expect(page).toHaveURL(/\/objednavka$/);
});

test("závazná objednávka s osobním předáním → potvrzení", async ({ page }) => {
  await addFromDetail(page, "drako-maly-dracek");
  await page.goto("/kosik");
  await page.getByTestId("go-checkout").click();
  await expect(page).toHaveURL(/\/objednavka$/);
  await fillCustomer(page);
  const submit = page.getByTestId("submit-order");
  await expect(submit).toHaveText("Objednávka zavazující k platbě");
  await page.locator("#f-accept_terms").check();
  await submit.click();
  await expect(page).toHaveURL(/\/objednavka\/dekujeme\?t=/);
  await expect(page.getByRole("heading", { name: "Děkujeme, Jana!" })).toBeVisible();
  await expect(page.getByTestId("order-number")).toHaveText(/^FIG-\d{4}-\d{6}$/);
  await expect(page.getByTestId("order-total")).toHaveText("179 Kč");
  // Cart is emptied after a successful order.
  await page.goto("/kosik");
  await expect(page.getByText("Košík je zatím prázdný")).toBeVisible();
});

test("zaslání = nezávazná poptávka → nabídka v administraci → přijetí zákazníkem", async ({ page, browser }) => {
  await addFromDetail(page, "rexi-dinosaurus");
  await page.goto("/objednavka");
  await fillCustomer(page, { phone: "+420 777 123 456" });
  await page.getByText("Zaslání po individuální domluvě").click();
  const submit = page.getByTestId("submit-order");
  await expect(submit).toHaveText("Odeslat nezávaznou poptávku");
  await expect(page.getByRole("radio", { name: /Platba při osobním předání/ })).toBeDisabled();
  await submit.click();
  await expect(page).toHaveURL(/\/objednavka\/dekujeme\?t=/);
  await expect(page.getByText("Nezávazná poptávka č.")).toBeVisible();
  await expect(page.getByTestId("order-total")).toHaveText("bude upřesněno");
  const number = (await page.getByTestId("order-number").textContent())!;
  const token = new URL(page.url()).searchParams.get("t")!;

  const admin = await browser.newPage();
  await adminLogin(admin);
  await admin.goto(`/admin/objednavky`);
  await admin.getByPlaceholder("FIG-2026-…").fill(number);
  await admin.getByRole("link", { name: number }).click();
  await admin.locator("#offer-shipping").fill("89");
  await admin.getByTestId("send-offer").click();
  await expect(admin.getByText("Nabídka odeslána zákazníkovi")).toBeVisible();
  await admin.close();

  await page.goto(`/poptavka/${token}`);
  await expect(page.getByTestId("offer-total")).toHaveText("268 Kč");
  await page.getByTestId("accept-offer").click();
  await expect(page.getByText("Pro závaznou objednávku je nutné souhlasit")).toBeVisible();
  await page.getByTestId("offer").getByRole("checkbox").check();
  await page.getByTestId("accept-offer").click();
  await expect(page.getByText(/Nabídku jsi přijal\(a\)/)).toBeVisible();
  await expect(page.getByTestId("order-total")).toHaveText("268 Kč");
});

test("administrace – přihlášení, objednávky a změna stavu", async ({ page }) => {
  await adminLogin(page);
  await page.goto("/admin/objednavky?status=new");
  await expect(page.getByRole("heading", { name: "Objednávky" })).toBeVisible();
  const firstFig = page.getByRole("link", { name: /^FIG-/ }).first();
  await expect(firstFig).toBeVisible();
  await firstFig.click();
  await page.getByTestId("status-select").selectOption("confirmed");
  await page.getByTestId("change-status").click();
  await expect(page.getByText("Stav změněn")).toBeVisible();
  await expect(page.locator("text=Potvrzená").first()).toBeVisible();

  // Product editing: change price and see it in the shop.
  await page.goto("/admin/produkty");
  await page.getByRole("link", { name: "Stojánek na Figulíka" }).click();
  await page.locator("#price").fill("45");
  await page.getByTestId("save-product").click();
  await expect(page.getByText("Produkt uložen")).toBeVisible();
  await page.goto("/figulici/stojanek-na-figulika");
  await expect(page.getByText("45 Kč").first()).toBeVisible();
});

test("administrace bez přihlášení nevrací data", async ({ request }) => {
  const res = await request.get("/api/admin/orders");
  expect(res.status()).toBe(401);
});
