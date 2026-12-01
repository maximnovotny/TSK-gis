import { expect, type Page } from "@playwright/test";

export const API = "http://127.0.0.1:8100";

export async function resetCart(page: Page) {
  await page.goto("/");
  await page.evaluate(() => window.localStorage.removeItem("figulici.cart.v1"));
}

export async function addFromDetail(page: Page, slug: string) {
  await page.goto(`/figulici/${slug}`);
  await page.getByTestId("add-to-order").click();
  await expect(page.getByTestId("cart-drawer")).toBeVisible();
  await page.getByRole("button", { name: "Pokračovat ve výběru" }).click();
}

export async function fillCustomer(page: Page, opts: { phone?: string } = {}) {
  await page.getByLabel("Jméno *").fill("Jana");
  await page.getByLabel("Příjmení *").fill("Testovací");
  await page.getByLabel("E-mail *").fill("jana.e2e@example.com");
  if (opts.phone) await page.locator("#f-phone").fill(opts.phone);
}

export async function adminLogin(page: Page) {
  await page.goto("/admin");
  await page.locator("#a-user").fill("admin");
  await page.locator("#a-pass").fill("e2e-admin-heslo");
  await page.getByRole("button", { name: "Přihlásit se" }).click();
  await expect(page.getByRole("heading", { name: "Přehled" })).toBeVisible();
}
