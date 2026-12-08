/**
 * 端到端冒烟测试（可选，不参与 CI）。
 *
 * 前置：
 *   1. 后端已在 http://localhost:8080 启动
 *   2. npm install 已执行（依赖 playwright-core）
 *   3. 本机装有 Edge 或 Chrome
 *
 * 运行：
 *   node e2e/smoke.mjs
 *   KP_BASE=http://localhost:8080 KP_OUT=./e2e/output node e2e/smoke.mjs
 */
import { chromium } from 'playwright-core'
import fs from 'node:fs'

const BASE = process.env.KP_BASE || 'http://localhost:8080'
const OUT = process.env.KP_OUT || './e2e/output'
const USER = process.env.KP_USER || 'demo'
const PASS = process.env.KP_PASS || 'demo123'

fs.mkdirSync(OUT, { recursive: true })

const errors = []
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
page.on('console', (m) => {
  if (m.type() === 'error') errors.push(m.text())
})
page.on('pageerror', (e) => errors.push('pageerror: ' + e.message))

async function shot(name) {
  await page.waitForTimeout(600)
  await page.screenshot({ path: `${OUT}/${name}.png` })
  console.log('shot:', name)
}

await page.goto(`${BASE}/#/login`, { waitUntil: 'networkidle' })
await page.fill('input[placeholder="请输入密码"]', PASS)
await page.click('button:has-text("登录")')
await page.waitForFunction(() => location.hash === '#/' || location.hash === '#', { timeout: 20000 })
await shot('01-dashboard')

for (const [path, name] of [
  ['/banks', '02-banks'],
  ['/knowledge', '03-knowledge'],
  ['/wrong', '04-wrong'],
  ['/stats', '05-stats'],
  ['/profile', '06-profile'],
  ['/exam', '07-exam']
]) {
  await page.goto(`${BASE}/#${path}`, { waitUntil: 'networkidle' })
  await shot(name)
}

console.log('console errors:', errors.length ? errors : 'none')
await browser.close()
process.exit(errors.length ? 1 : 0)
