// Pictures of cards.html: node cards.mjs <folder with fonts/> <folder with the screens>
import { createRequire } from 'module'
import { copyFileSync, mkdirSync, rmSync, symlinkSync } from 'fs'
import { dirname, join } from 'path'
import { fileURLToPath } from 'url'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT || 'playwright')
const [work, shots] = process.argv.slice(2)
mkdirSync(join(work, 'cards'), { recursive: true })
const here = dirname(fileURLToPath(import.meta.url))
copyFileSync(join(here, 'cards.html'), join(work, 'cards.html'))
copyFileSync(join(here, '../../docs/icon.svg'), join(work, 'icon.svg'))
rmSync(join(work, 'shots'), { force: true })
symlinkSync(shots, join(work, 'shots'))
const b = await chromium.launch()
// The banner is the first thing people see, so it's made twice as sharp as the rest.
for (const [sharp, which] of [[2, '#banner'], [1, '.card:not(#banner)']]) {
  const p = await b.newPage({ viewport: { width: 1600, height: 1000 }, deviceScaleFactor: sharp })
  await p.goto(`file://${work}/cards.html`)
  await p.evaluate(() => document.fonts.ready)
  for (const c of await p.locator(which).all()) {
    await c.screenshot({ path: `${work}/cards/${await c.getAttribute('id')}.png`, omitBackground: true })
  }
}
await b.close()
