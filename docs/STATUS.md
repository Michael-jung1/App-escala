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
1. `feat/infra-supabase` — EM ANDAMENTO (schema, RLS, RPC validação de código, auth coordenador, tipos, client)
2. `feat/codigo-paroquia-lembrado` — gate de entrada, lembra no device, limpa offline ao trocar código
3. `feat/minha-escala` — busca, lembra nome, só futuras
4. `feat/escala-dia-calendario` — calendário, filtro igreja, agrupado por dia, dias passados
5. `feat/coordenador-publicacao` — login coordenador, importar planilha, prévia com avisos, publicar rascunho/publicado

## Entregas concluídas
- (nenhuma ainda)

## Pendências
- Entregas 2 a 5
- Backup/exportação CSV/JSON
- Testes RLS e código (dentro da entrega 1)
- Roteiro de teste para o piloto após cada entrega
