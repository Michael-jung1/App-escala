# Progresso - Escala Litúrgica (Next.js + Supabase PWA)

## Visão geral
PWA Next.js 14 + Supabase (PostgreSQL + Auth + RLS), hospedado na Vercel (free). App Android (SQLCipher) mantido como referência, não será alterado.

## Estado atual
- Supabase: schema.sql aplicado (tabelas + RLS); pgcrypto instalado; RPC `validar_codigo_paroquia` aplicado e testado.
- Políticas RLS apertadas aplicadas (migração 002); privilégios de anon revogados; arquivos `leitura_publica_escala.sql` e `privilegios_anon.sql` removidos.
- Arquivo de testes RLS reescrito com harness `test_results` + `registrar_resultado` (40 casos, aprovados no projeto de teste).
- Etapa 2 concluída: login/logout do coordenador com `@supabase/ssr` (@supabase/supabase-js ^2.114.0), auth-gate via `middleware.js` em `/coordenador`, `CoordenadorGate` exige linha em `coordenadores`, `Nav` mostra Entrar/Sair. Build ✅.
- Correção bug login: `signInWithPassword({ email, senha })` → `{ email, password: senha }`; build ✅.

## Em andamento
- Criação do primeiro admin pelo piloto (Authentication > Users, Auto Confirm) e vínculo em `coordenador_igreja`.

## Pendências
- Etapa 3 (login anônimo, membro_paroquia gravado pelo RPC, limites por usuário, "Sair" limpa cache PWA, link "Sou coordenador", testes negativos) — plano aprovado, não implementado.
- Testar bloqueio de tentativas após 30 min no Supabase real.

## Próximos 3 passos
1. Piloto criar primeiro admin no painel Supabase e vinculá-lo às igrejas em `coordenador_igreja`.
2. Implementar Etapa 3 (login anônimo + membro_paroquia via RPC).
3. Testar contra Supabase real (RLS, login coordenador, membro_paroquia).

## Decisões e avisos
- `.env.local` não é commitado (segredo).
- pgcrypto em schema `extensions` exigiu `extensions.crypt()` no RPC.
- Limite de tentativas conta por device_id (qualquer código errado soma no mesmo contador).
- Next.js 14.2.15 (não 16): `middleware.js` na raiz, não proxy.
- `@supabase/ssr` exige `@supabase/supabase-js` ^2.114.0; atualizado sem `--force`.

## Histórico
- 2026-12-28: Etapa 2 (auth coordenador) implementada; teste RLS reescrito; correção bug chave `senha`→`password` no login; build verde.
