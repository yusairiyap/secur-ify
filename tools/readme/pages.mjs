// Pictures of pages.html for ScreensTestReadme: node pages.mjs <folder with fonts/> <output folder>
import { createRequire } from 'module'
import { copyFileSync, mkdirSync } from 'fs'
import { dirname, join } from 'path'
import { fileURLToPath } from 'url'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT || 'playwright')
const [work, out] = process.argv.slice(2)
mkdirSync(out, { recursive: true })
copyFileSync(join(dirname(fileURLToPath(import.meta.url)), 'pages.html'), join(work, 'pages.html'))
const b = await chromium.launch()
const shoot = async (name, id, width, height, scale) => {
  const p = await b.newPage({ viewport: { width, height }, deviceScaleFactor: scale })
  await p.goto(`file://${work}/pages.html#${id}`)
  await p.evaluate(() => document.fonts.ready)
  await p.screenshot({ path: `${out}/${name}.png` })
  await p.close()
}
for (const id of ['hike', 'food', 'docs', 'city']) {
  await shoot(`${id}-phone`, id, 411, 900, 3)
  await shoot(`${id}-pane`, id, 640, 800, 2)
}
await shoot('wall', 'wall', 900, 1200, 2)
for (const id of ['hike', 'food', 'docs', 'city', 'music', 'book']) await shoot(`i-${id}`, `i-${id}`, 64, 64, 3)
await b.close()
