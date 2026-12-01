import { expect, test } from "@playwright/test";
import { fillCustomer, resetCart } from "./helpers";

test.beforeEach(async ({ page }) => resetCart(page));

test("mobilní zobrazení – spodní navigace, filtry a objednávka", async ({ page }) => {
  await page.goto("/");
  const nav = page.getByTestId("bottom-nav");
  await expect(nav).toBeVisible();
  for (const label of ["Domů", "Figulíci", "Balíčky", "Košík"]) await expect(nav.getByRole("link", { name: label })).toBeVisible();
  // No horizontal scrolling on a phone.
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
  expect(overflow).toBeLessThanOrEqual(0);

  await nav.getByRole("link", { name: "Figulíci" }).click();
  await page.getByTestId("open-filters").click();
  await page.getByRole("dialog").getByLabel("Kategorie").selectOption("dracci");
  await page.getByTestId("apply-filters").click();
  await expect(page.getByTestId("result-count")).toHaveText("1 Figulík");

  await page.getByRole("link", { name: "Drako – malý dráček" }).first().click();
  await page.getByTestId("add-to-order-mobile").click();
  await page.getByRole("link", { name: "Zobrazit košík a objednat" }).click();
  await page.getByTestId("go-checkout").click();
  await fillCustomer(page);
  await page.locator("#f-accept_terms").check();
  const submit = page.getByTestId("submit-order");
  await submit.evaluate((el) => el.scrollIntoView({ block: "center" }));
  // The bottom navigation must not cover the order button.
  const btn = await submit.boundingBox();
  const bar = await nav.boundingBox();
  expect(btn && bar && btn.y + btn.height <= bar.y).toBeTruthy();
  await submit.click();
  await expect(page.getByTestId("order-number")).toHaveText(/^FIG-/);
});
