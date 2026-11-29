import fs from 'node:fs';
import path from 'node:path';
import { expect, test } from '@playwright/test';

function readEnvPasswords(): Record<string, string> {
  const envMap: Record<string, string> = {};
  const candidates = [
    path.resolve(process.cwd(), '.env'),
    path.resolve(process.cwd(), '../../.env'),
  ];
  for (const filePath of candidates) {
    if (fs.existsSync(filePath)) {
      const content = fs.readFileSync(filePath, 'utf8');
      for (const line of content.split(/\r?\n/)) {
        const match = line.match(/^([^#=]+)=(.*)$/);
        if (match) {
          envMap[match[1].trim()] = match[2].trim();
        }
      }
      break;
    }
  }
  return envMap;
}

test('full console navigation, incident drill-down, lab scenarios, and audit verification', async ({
  page,
}) => {
  const envMap = readEnvPasswords();
  const adminPassword = process.env.SEED_ADMIN_PASSWORD || envMap.SEED_ADMIN_PASSWORD;
  expect(adminPassword, 'SEED_ADMIN_PASSWORD must be configured locally').toBeTruthy();

  const consoleErrors: string[] = [];
  const pageErrors: string[] = [];
  const serverErrors: string[] = [];

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      consoleErrors.push(msg.text());
    }
  });
  page.on('pageerror', (err) => {
    pageErrors.push(err.message);
  });
  page.on('response', (res) => {
    if (res.status() >= 500) {
      serverErrors.push(`${res.status()} ${res.url()}`);
    }
  });

  await page.goto('/login');
  await expect(page.getByText('InfraCare')).toBeVisible();
  await page.getByLabel('Username').fill('admin');
  await page.getByLabel('Password').fill(adminPassword!);
  await page.getByRole('button', { name: /Sign in/i }).click();

  await expect(page).toHaveURL(/\/(overview)?$/);
  await expect(page.getByText(/nw-storefront/i)).toBeVisible({ timeout: 15000 });
  // Clear expected unauthenticated /auth/me probe 401 before login
  consoleErrors.length = 0;

  // Navigate to Incidents and inspect INC detail + tabs
  await page.goto('/incidents');
  await expect(page.getByText(/INC-/i).first()).toBeVisible({ timeout: 15000 });
  await page.getByText(/INC-\d+/).first().click();
  await expect(page).toHaveURL(/\/incidents\/[0-9a-f-]+/i);
  await expect(page.getByRole('heading', { name: /Activity/i })).toBeVisible({ timeout: 10000 });
  await expect(page.getByRole('heading', { name: /Impact/i })).toBeVisible({ timeout: 10000 });

  // Navigate across all top-level console routes
  const routes: Array<[string, RegExp]> = [
    ['/board', /OPEN/i],
    ['/customers', /Northwind/i],
    ['/services', /nw-storefront/i],
    ['/tickets', /Ticket|Service Requests/i],
    ['/knowledge', /Knowledge/i],
    ['/reports', /Summary|Availability|SLO/i],
    ['/lab', /Scenario|Lab/i],
    ['/admin', /Audit|Users/i],
  ];

  for (const [route, marker] of routes) {
    await page.goto(route);
    await expect(page.getByText(marker).first()).toBeVisible({ timeout: 15000 });
  }

  // Trigger Audit chain verification in Admin
  const auditTab = page.getByRole('tab', { name: /Audit/i });
  if (await auditTab.count()) {
    await auditTab.click();
  }
  const verifyBtn = page.getByRole('button', { name: /Verify/i });
  if (await verifyBtn.count()) {
    await verifyBtn.first().click();
    await expect(page.getByText(/valid|verified/i).first()).toBeVisible({ timeout: 10000 });
  }

  expect(pageErrors, `Uncaught page errors: ${pageErrors.join('; ')}`).toEqual([]);
  expect(consoleErrors, `Console errors: ${consoleErrors.join('; ')}`).toEqual([]);
  expect(serverErrors, `HTTP 5xx errors: ${serverErrors.join('; ')}`).toEqual([]);
});
