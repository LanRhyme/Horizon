// Run with the extracted official @tabler/icons npm package directory.
// Android builds use the checked-in vectors and never need Node or npm.
import { copyFileSync, mkdirSync, readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const pkg = process.argv[2]
if (!pkg) throw new Error('Usage: node tools/update-tabler.mjs <package-directory>')
const load = file => JSON.parse(readFileSync(resolve(pkg, file), 'utf8'))
const { name, version, license } = load('package.json')
if (name !== '@tabler/icons' || license !== 'MIT') throw new Error('Expected @tabler/icons under MIT')

const main = fileURLToPath(new URL('../app/src/main/', import.meta.url))
const src = resolve(main, 'java/top/lanrhyme/horizon')
const names = new Set()
for (const file of readdirSync(src)) {
  if (!file.endsWith('.kt') || file === 'Tabler.kt') continue
  const code = readFileSync(resolve(src, file), 'utf8')
  for (const match of code.matchAll(/\bTabler\.(\w+)/g)) names.add(match[1])
}

const outline = load('tabler-nodes-outline.json')
const filled = load('tabler-nodes-filled.json')
const lines = [
  '// Generated from @tabler/icons ' + version + ' by tools/update-tabler.mjs.',
  '// MIT license in assets/licenses/tabler-icons.txt',
  'package top.lanrhyme.horizon', '', 'internal object Tabler {',
]
for (const id of [...names].sort()) {
  const solid = id.endsWith('Filled')
  const key = id.replace(/Filled$/, '').replace(/([a-z])([A-Z0-9])/g, '$1-$2').toLowerCase()
  const nodes = (solid ? filled : outline)[key]
  if (!nodes) throw new Error('Unknown Tabler icon: ' + key)
  const data = nodes.map(([tag, attrs]) => {
    if (tag !== 'path' || Object.keys(attrs).length !== 1 || !attrs.d?.startsWith('M'))
      throw new Error('Unsupported vector node in ' + key)
    return attrs.d
  }).join(' ')
  lines.push('    val ' + id + ' by tablerIcon("' + key + '", "' + data + '"' + (solid ? ', filled = true' : '') + ')')
}
writeFileSync(resolve(src, 'Tabler.kt'), [...lines, '}', ''].join('\n'))
mkdirSync(resolve(main, 'assets/licenses'), { recursive: true })
copyFileSync(resolve(pkg, 'LICENSE'), resolve(main, 'assets/licenses/tabler-icons.txt'))
console.log('Imported ' + names.size + ' Tabler icons from ' + version)
