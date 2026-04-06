import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        // X5 인증키가 localhost:8080 기준으로 발급되어 있으므로
        // Origin 헤더를 서버 주소로 덮어써서 403 방지
        headers: { origin: 'http://localhost:8080' }
      },
      '/dx5': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        headers: { origin: 'http://localhost:8080' }
      }
    }
  }
})
