# STATUS — Escala Litúrgica (Next.js + Supabase)

## Aprovação
- Data: 2026-12-27
- Piloto aprovou com correções; entrega 1 autorizada.
- Perfil: Lite (build passa, testes críticos RLS + código, sem dados reais de menores).

## O que foi aprovado (resumo)
- Arquitetura: Next.js (App Router) como PWA + Supabase (PostgreSQL + Auth + RLS), hospedado na Vercel, tudo free. Sem servidor separado.
- Um só código de paróquia para as 3 igrejas, guardado como **hash**; leitura pública só via **RPC** que valida o código e limita tentativas.
- Código validado em **toda consulta**, não só na entrada.
- Importação v1: só planilha no navegador, sem IA, edição manual, nomes reduzidos (primeiro nome + inicial), arquivo original não guardado.
- Publicação: período publicado permanece visível; edições geram rascunho separado que substitui só ao publicar.
- Nomes iguais: cadastro de pessoas com **ID fixo**; coordenador confirma quem é quem em caso de dúvida.
- Migração: não há servidor antigo; dados estão local no app Android (SQLCipher). Reimportar planilhas antigas.

## Entregas (ordem)
1. `5e711614` feat(escala): suporte a múltiplas pessoas, horário e publicação atômica — CONCLUÍDA
2. `9bed5abb` feat(web): formata datas BR, busca com destaque em escala e agrupamento mensal — CONCLUÍDA
3. `6348a552` feat(coordenador): importa CSV com prévia, validações e suporte a horário — CONCLUÍDA
4. `4a7fecbf` feat(coordenador): edita prévia e salva rascunho em pessoas, postos e escalacoes — CONCLUÍDA
5. `42bc3ba7` feat(pwa): salva última escala no localStorage para leitura offline — CONCLUÍDA
6. Item 6 (escala múltipla) — CONCLUÍDA (mesmos commits acima)
7. Item 7 (funcionalidades: busca/destaque/calendário/importação/offline) — CONCLUÍDA (mesmos commits acima)
8. Item 8 (documentação) — EM ANDAMENTO (este plano)

## Entregas concluídas
- Itens 1 a 7 da entrega 1 (infra Supabase) na branch `backup-notebook-2026`

## Pendências
- Aplicar migrações no Supabase de teste (schema.sql → rpc/validar_codigo_paroquia.sql → 002 → 003 → 004_rls_pares.sql → 005_escala_multipla.sql → 004_rls_testes.sql com ROLLBACK) e aprovar com o piloto.
- Backup/exportação CSV/JSON.
- Testes RLS e código.
- Roteiro de teste para o piloto após cada entrega.
- Decidir sobre abertura de PRs (usuário decide; nunca fazer merge/close sozinho).
