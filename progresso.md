# Progresso - Escala Litúrgica (Next.js + Supabase PWA)

## Visão geral
PWA Next.js 14 + Supabase (PostgreSQL + Auth + RLS), hospedado na Vercel (free). App Android (SQLCipher) mantido como referência, não será alterado.

## Estado atual
- Branch `feat/web-pwa-supabase-pr` em `96d7e0f2` (push feito), build `npm run build` verde. Diff vs `origin/main`: 44 arquivos (apenas web/Supabase/docs), zero Android.
- Commits na branch: 76379860 (isola PWA/Supabase/docs em branch limpa), d5875af3 (403 coordenador_igreja, edita função, máscaras data/horário), 2ad8ec46 (bloqueia data/horário impossíveis na digitação, impede salvar linha inválida), 79bfa527 (valida campos manuais em tempo real, remove avisos presos), f906ca46 (corrige igreja do período, permite criar rascunho), 82e28365 (docs sessão concluída), 1b605811 (docs etapa 2), d8706a73 (registra SW no App Router, exclui app-build-manifest, exibe Sair e preserva cache offline), 31ac94ef (pre-cacheia shells offline, separa cache, trata validação offline e corrige Sair), 96d7e0f2 (ignora artefatos web no .gitignore).
- Supabase: schema.sql + RPC validar_codigo_paroquia aplicados e testados; migrações 002 → 005 validadas no projeto de teste (40 casos, 0 falhas); `006_fix_coordenador_igreja_select.sql` criada e testada no Supabase de teste (idempotente: grant SELECT + RLS policy `coordenador_igreja_own_links`), não aplicada no real.
- Etapa 2 concluída até `f906ca46`: login/logout coordenador `@supabase/ssr`, middleware.js auth-gate em /coordenador, CoordenadorGate exige linha em coordenadores, Nav Entrar/Sair; fluxo de importação CSV com prévia, criação de período rascunho, validação de campos em tempo real e publicação atômica. Build ✅.
- `limparSessaoPar` limpa todos os caches `escala_offline_*` (não só o da paróquia atual).

## Em andamento
- (nada)

## Pendências
- Testar visão de membro em aba anônima (/escala, /calendario, múltiplas pessoas + horário, modo Offline, Logout validando limpeza cache escala_offline_*).
- Aplicar migrações no Supabase de teste e aprovar com o piloto (usuário decide; não aplicar sozinho).
- Marcar Draft PR #3 como Ready for review e fazer merge para main (usuário decide; nunca fazer merge/close sozinho).
- Planejar backup do banco e aplicação das migrações 002-006 no Supabase real (apenas com aprovação explícita do piloto).
- Bug menor separado: app grava inicial já com ponto (`S.`) e schema.sql adiciona outro em `nome_exibicao`, resultando em `S..`.

## Próximos 3 passos
1. (feito) Atualizar docs e commitar sem push.
2. Testar visão de membro em aba anônima (/escala, /calendario, múltiplas pessoas + horário, modo Offline, Logout validando limpeza cache escala_offline_*).
3. Decidir com o piloto sobre PR #3 ready for review e migrações 002-006 no Supabase de teste.

## Decisões e avisos
- `.env.local` não é commitado (segredo).
- Não comitar/push sem pedido explícito do usuário.
- Não aplicar SQL no Supabase de teste sem aprovação explícita do usuário.
- Ordem das migrações para produção: schema.sql → rpc/validar_codigo_paroquia.sql → 002 → 003 → 004_rls_pares.sql → 005_escala_multipla.sql → 006_fix_coordenador_igreja.sql (006 não altera 002-005).
- Limite de tentativas da RPC `validar_codigo_paroquia` conta por `auth.uid()` (não `device_id`).
- `limparSessaoPar` limpa todos os caches `escala_offline_*`.

## Histórico
- 2026-12-30: `.gitignore` atualizado com regras do app web (`node_modules/`, `.next/`, `.env.local*`, `public/sw.js`, `public/workbox-*.js`, `npm-debug.log*`); commit `96d7e0f2` pushado para `origin/feat/web-pwa-supabase-pr`.
- 2026-12-30: registro manual do Service Worker no `nav.jsx` (next-pwa não auto-registra no App Router), `buildExcludes` do `app-build-manifest.json` no `next.config.js`, `ParoquiaGate` preserva cache offline sem rede (não redireciona para `/?aviso=revalidar` quando há sessão local), botão "Sair" visível para membro com sessão de paróquia, `limparSessaoPar` coleta chaves antes de remover (não pula chaves), `app/page.jsx` trata `offline` no submit e reseta `loading` no `finally`.
- 2026-12-30: PWA/Supabase separado em branch `feat/web-pwa-supabase-pr` a partir de `origin/main` (44 arquivos, zero Android); migração `006_fix_coordenador_igreja_select.sql` criada e testada no Supabase de teste; corrigidos 403 em coordenador_igreja, salvamento silencioso, edição de função, máscaras data/horário impossíveis e validação em tempo real; etapa 2 concluída (auth coordenador, importação CSV com prévia, período rascunho, publicação atômica) até `f906ca46`; Draft PR #3 aberto.
- 2026-12-29: Item 8 (documentação) — atualizado README.md, docs/arquitetura.md, docs/STATUS.md, CLAUDE.md e progresso.md com os 8 itens concluídos.
- 2026-12-28: Etapa 2 (auth coordenador) implementada; teste RLS reescrito; correção bug chave `senha`→`password` no login; build verde.
