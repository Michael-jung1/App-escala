# Lições — Escala Litúrgica

- **2026-12-28 — Chave `password` no `signInWithPassword`:** a tela de login enviava `{ email, senha }` (chave `senha`), que o Supabase ignora; o REST direto funcionava porque envia `password`. Sempre conferir o nome exato da chave esperado pela SDK. Corrigido em `app/auth/login/page.jsx`.
- **2026-12-30 — Ordem de migrações importa:** o `grant select` para `authenticated` em `coordenador_igreja` vem em 003, depois de 002; a ausência causou 403 até ser corrigido com a idempotente 006 (sem reescrever 002-005).
- **2026-12-30 — Nunca usar `git add .`:** o `.gitignore` não cobre segredos e artefatos de build (`.env.local*`, `Senha-banco-de-dados-supabase.txt`, `app/google-services.json`, `node_modules/`, `.next/`, `public/sw.js`, `public/workbox-*.js`). Adicionar arquivos pelo nome com `git add <arquivo1> <arquivo2>`.
- **2026-12-30 — Build com dev aberto:** se rodar `npm run build` com o `npm run dev` aberto, limpar `.next` e reiniciar o servidor de desenvolvimento.
- **2026-12-30 — Bug `S..` em `nome_exibicao`:** o app grava a inicial já com ponto (`S.`) e o `schema.sql` adiciona outro ponto, resultando em `S..`. Bug menor separado, corrigir fora desta entrega.
