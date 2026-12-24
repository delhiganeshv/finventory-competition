import { defineConfig, type Connect, type Plugin } from 'vite'
import vue from '@vitejs/plugin-vue'

const backend = 'http://127.0.0.1:8080'
// Reserve backend paths before Vite's HTML history fallback, including OAuth callbacks.
const proxy = {
  '^/api(?:[/?]|$)': backend,
  '^/oauth2(?:[/?]|$)': backend,
  '^/login/oauth2(?:[/?]|$)': backend,
  '^/swagger-ui(?:/|\\.html(?:\\?|$)|[?]|$)': backend,
  '^/v3/api-docs(?:/|\\.yaml(?:\\?|$)|[?]|$)': backend,
  '^/webjars(?:[/?]|$)': backend,
}

const reservedBackend = Object.keys(proxy).map(pattern => new RegExp(pattern))
const staticRoute = /^\/(?:assets|licenses|src|node_modules|@[^/]*)(?:\/|$)/

const historyFallback: Connect.NextHandleFunction = (request, _response, next) => {
  const path = request.url?.split('?')[0] ?? '/'
  // Static middleware and backend proxies run first. Only HTML page requests fall back.
  if ((request.method === 'GET' || request.method === 'HEAD') &&
      request.headers.accept?.includes('text/html') && !path.includes('.') && !staticRoute.test(path) &&
      !reservedBackend.some(pattern => pattern.test(path))) {
    request.url = '/index.html'
  }
  next()
}

const frontendHistory: Plugin = {
  name: 'finventory-frontend-history',
  configureServer(server) {
    return () => server.middlewares.use(historyFallback)
  },
  configurePreviewServer(server) {
    return () => server.middlewares.use(historyFallback)
  },
}

export default defineConfig({
  // Disable Vite's unconditional SPA fallback in favor of the scoped one above.
  appType: 'mpa',
  plugins: [vue(), frontendHistory],
  css: {
    preprocessorOptions: {
      scss: { quietDeps: true },
    },
  },
  server: {
    host: '127.0.0.1',
    proxy,
  },
  preview: { host: '127.0.0.1', proxy },
})
