// Muda a cada build para o SW atualizar o HTML pré-cacheado.
const revisao = Date.now().toString()

const withPWA = require('next-pwa')({
  dest: 'public',
  register: true,
  skipWaiting: true,
  disable: process.env.NODE_ENV === 'development',
  buildExcludes: [/app-build-manifest\.json$/],
  // Shells estáticos (sem dados de usuário) disponíveis offline desde a instalação.
  additionalManifestEntries: [
    { url: '/', revision: revisao },
    { url: '/escala', revision: revisao },
    { url: '/calendario', revision: revisao },
    { url: '/manifest.json', revision: revisao },
  ],
})

module.exports = withPWA({
  reactStrictMode: true,
})
