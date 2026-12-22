// Pictures of cards.html: node cards.mjs <folder with fonts/> <folder with the screens>
import { createRequire } from 'module'
import { copyFileSync, mkdirSync, rmSync, symlinkSync } from 'fs'
import { dirname, join } from 'path'
import { fileURLToPath } from 'url'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT || 'playwright')
const [work, shots] = process.argv.slice(2)
mkdirSync(join(work, 'cards'), { recursive: true })
copyFileSync(join(dirname(fileURLToPath(import.meta.url)), 'cards.html'), join(work, 'cards.html'))
rmSync(join(work, 'shots'), { force: true })
symlinkSync(shots, join(work, 'shots'))
const b = await chromium.launch()
const p = await b.newPage({ viewport: { width: 1600, height: 1000 } })
await p.goto(`file://${work}/cards.html`)
await p.evaluate(() => document.fonts.ready)
for (const c of await p.locator('.card').all()) {
  await c.screenshot({ path: `${work}/cards/${await c.getAttribute('id')}.png`, omitBackground: true })
}
await b.close()
