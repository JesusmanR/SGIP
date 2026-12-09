import { chromium, abrir, ir, urlWeb } from './comun.mjs'
const nav = await chromium.launch()
const { page } = await abrir(nav, 'admin')
for (const r of process.argv.slice(2)) {
  await ir(page, r)
  console.log('====', r, page.url())
  console.log((await page.locator('main, body').first().innerText()).slice(0, 1500))
}
await nav.close()
