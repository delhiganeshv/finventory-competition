import { createApp } from 'vue'
import App from './App.vue'
import './styles/main.scss'

const systemTheme = window.matchMedia('(prefers-color-scheme: dark)')

function applySystemTheme(): void {
  document.documentElement.dataset.bsTheme = systemTheme.matches ? 'dark' : 'light'
}

applySystemTheme()
systemTheme.addEventListener('change', applySystemTheme)

createApp(App).mount('#app')
