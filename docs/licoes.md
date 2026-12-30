# Lições — Escala Litúrgica

- **2026-12-28 — Chave `password` no `signInWithPassword`:** a tela de login enviava `{ email, senha }` (chave `senha`), que o Supabase ignora; o REST direto funcionava porque envia `password`. Sempre conferir o nome exato da chave esperado pela SDK. Corrigido em `app/auth/login/page.jsx`.
