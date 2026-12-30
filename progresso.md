# Progresso - Escala Litúrgica (Next.js + Supabase PWA)

## Visão geral
PWA Next.js 14 + Supabase (PostgreSQL + Auth + RLS), hospedado na Vercel (free). App Android (SQLCipher) mantido como referência, não será alterado.

## Estado atual
- Itens 1-8 concluídos na branch `backup-notebook-2026` (commits: 5e711614, 9bed5abb, 6348a552, 4a7fecbf, 42bc3ba7, 1a9d8044, 569ef6e1 — todos com build verde). Hash do item 8: `1a9d8044`. Commit 569ef6e1: fix(sql) das 3 migrações validadas nos testes RLS.
- Supabase: schema.sql aplicado (tabelas + RLS); pgcrypto instalado; RPC `validar_codigo_paroquia` aplicado e testado.
- Políticas RLS apertadas validadas no projeto de teste (migrações 002 → 005; `004_rls_testes.sql` com ROLLBACK — resultado: 14 PASSOU, 0 FALHOU); privilégios de anon revogados; arquivos `leitura_publica_escala.sql` e `privilegios_anon.sql` removidos. Migrações pendentes de execução no Supabase de teste para aprovação final do piloto.
- Arquivo de testes RLS reescrito com harness `test_results` + `registrar_resultado` (40 casos, aprovados no projeto de teste).
- Etapa 2 concluída: login/logout do coordenador com `@supabase/ssr` (@supabase/supabase-js ^2.114.0), auth-gate via `middleware.js` em `/coordenador`, `CoordenadorGate` exige linha em `coordenadores`, `Nav` mostra Entrar/Sair. Build ✅.
- Correção bug login: `signInWithPassword({ email, senha })` → `{ email, password: senha }`; build ✅.
- Item 8 (documentação) concluído: README.md, docs/arquitetura.md, docs/STATUS.md, CLAUDE.md (seção web) e progresso.md atualizados com os 8 itens.

## Em andamento
- (nada)

## Pendências
- Etapa 3 (login anônimo, membro_paroquia gravado pelo RPC, limites por usuário, "Sair" limpa cache PWA, link "Sou coordenador", testes negativos) — plano aprovado, não implementado.
- Testar bloqueio de tentativas após 30 min no Supabase real.
- Aplicar migrações no Supabase de teste e aprovar com o piloto.
- Decidir sobre abertura de PRs (usuário decide; nunca fazer merge/close sozinho).

## Próximos 3 passos
1. Aplicar migrações no Supabase de teste (schema.sql → rpc/validar_codigo_paroquia.sql → 002 → 003 → 004_rls_pares.sql → 005_escala_multipla.sql → 004_rls_testes.sql com ROLLBACK) e aprovar com o piloto.
2. Piloto criar primeiro admin no painel Supabase e vinculá-lo às igrejas em `coordenador_igreja`.
3. Decidir sobre abertura de PRs (usuário decide; nunca fazer merge/close sozinho).

## Decisões e avisos
- `.env.local` não é commitado (segredo).
- Não alterar código de aplicação, SQL nem arquivos do Android no item 8 (documentação apenas).
- Não comitar/push sem pedido explícito do usuário.
- Não aplicar SQL no Supabase de teste sem aprovação explícita do usuário.
- pgcrypto em schema `extensions` exigiu `extensions.crypt()` no RPC.
- Limite de tentativas da RPC `validar_codigo_paroquia` conta por `auth.uid()` (não mais por `device_id`, que era bypassável trocando de aparelho).
- Next.js 14.2.15 (App Router), `@supabase/ssr` exige `@supabase/supabase-js` ^2.114.0; atualizado sem `--force`.

## Histórico
- 2026-12-29: Item 8 (documentação) — atualizado README.md, docs/arquitetura.md, docs/STATUS.md, CLAUDE.md e progresso.md com os 8 itens concluídos e hashes dos commits 5e711614, 9bed5abb, 6348a552, 4a7fecbf, 42bc3ba7.
- 2026-12-28: Etapa 2 (auth coordenador) implementada; teste RLS reescrito; correção bug chave `senha`→`password` no login; build verde.
