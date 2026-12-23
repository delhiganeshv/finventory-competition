import { createApp } from 'vue'
import App from './App.vue'
import { useAppearance } from './composables/useAppearance'
import '@fontsource-variable/red-hat-text'
import '@fontsource-variable/instrument-sans'
import './styles/main.scss'

useAppearance()
createApp(App).mount('#app')
