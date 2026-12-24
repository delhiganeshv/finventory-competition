import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { createAppRouter } from './router'
import { useAppearance } from './composables/useAppearance'
import '@fontsource-variable/red-hat-text'
import '@fontsource-variable/instrument-sans'
import './styles/main.scss'

useAppearance()
const pinia = createPinia()
createApp(App).use(pinia).use(createAppRouter(pinia)).mount('#app')
