import { createApp } from 'vue'
import { createPinia } from 'pinia' // 确保导入 createPinia
import piniaPluginPersistedstate from 'pinia-plugin-persistedstate'

import App from './App.vue' // 确保导入 App 组件
import './main.css'

// 导入路由 (如果用到才导入，没用可以注释掉)
import router from './router'

// 注册 SVG Icon (如果用到才导入，没用可以注释掉)
import 'virtual:svg-icons-register'

// 1. 创建 Pinia 实例并应用持久化插件
const pinia = createPinia()
pinia.use(piniaPluginPersistedstate)

// 2. 创建 Vue 应用
const app = createApp(App)

// 3. 挂载 Pinia
app.use(pinia)

// 4. 挂载路由 (如果用了的话)
app.use(router)

// 5. 挂载应用
app.mount('#app')