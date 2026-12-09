import { defineConfig } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'
import { resolve } from 'node:path'
import { readFileSync } from 'node:fs'

const androidStrings = readFileSync(resolve(import.meta.dirname, '../app/src/main/res/values/strings.xml'), 'utf8')
const googleWebClientId = androidStrings.match(/<string name="google_web_client_id">([^<]+)<\/string>/)?.[1]?.trim()
if (!googleWebClientId) throw new Error('Missing Google Web OAuth client ID in Android strings.xml')

export default defineConfig({
  base: './',
  define: { __PLUME_GOOGLE_CLIENT_ID__: JSON.stringify(googleWebClientId) },
  publicDir: 'public',
  resolve: {
    alias: { '@android-font': resolve(import.meta.dirname, '../app/src/main/res/font') },
  },
  server: { fs: { allow: ['..'] } },
  plugins: [VitePWA({
    registerType: 'autoUpdate',
    includeAssets: ['plume.png'],
    manifest: {
      id: './',
      name: 'Plume',
      short_name: 'Plume',
      lang: 'fr',
      start_url: './',
      scope: './',
      display: 'standalone',
      theme_color: '#faf7f2',
      background_color: '#faf7f2',
      icons: [
        { src: 'plume.png', sizes: '192x192', type: 'image/png' },
        { src: 'plume-512.png', sizes: '512x512', type: 'image/png' },
      ],
    },
    workbox: { globPatterns: ['**/*.{html,js,css,png,ttf,woff2,webmanifest}'] },
  })],
})
