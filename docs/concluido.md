# Funcionalidades concluídas — Escala Litúrgica

> Inventário por área (1–2 linhas cada). Ler (ou usar rg) para saber se algo já existe antes de criar. Detalhes de sessão: `docs/historico.md`. Todas com build e testes passando na data indicada.

- **Banco de dados**: schema v2 (igreja, periodo_escala, posto, escalacao, coordenador, coordenador_igreja), índices, `is_admin`, `versao_sync`; v4 com `horario_missa`. SQLCipher com migração transparente texto-puro → criptografado na 1ª execução; asset `escala.db` pré-carregado. SQLCipher 4.6.1 (2026-11-04).
- **Segurança**: `SecurityUtils` (PBKDF2 210k iterações, `verifyAccessCode` com migração de plaintext/SHA-256 no login, `generateSecureAccessCode` sem 0/O/1/I, `sanitizeInput`, `escapeSqliteLike`), `EncryptedSharedPreferences`, `allowBackup=false`.
- **Rate limiting**: `CoordenadorLockoutManager` — 5 falhas → bloqueio de 30 s, persistido, sobrevive a reinício do processo.
- **Painel do coordenador**: login, primeiro acesso, dashboard, gestão de acessos admin, sync cloud (Firestore, publicar/baixar períodos por igreja).
- **Importação — foto/IA** (Etapa A): ML Kit Document Scanner → `ImageResizer` → `ExtratorEscala` + `FirebaseAiLogicGeminiClient` (retry 2 s/4 s em 503) → validação → revisão → MERGE atômico.
- **Importação — Excel/CSV** (Etapa 1B, 2026-10-24): 3 layouts (matriz mensal, matriz curta, lista de cartaz), `ResolvedorDatas`, células especiais, 20+ funções canônicas + Levenshtein, postos repetidos, importação parcial com preview, `ComplementoMetadadosScreen`.
- **Importação — OCR local** (Etapa 2, 2026-10-26): `OcrLocal`, `ReconstrutorDeGrade`, PDF até 10 páginas, `celulasIncertas` → confiança MEDIA/BAIXA.
- **Importação — UI**: Excel como opção principal (2026-11-01; 4 botões no Coordenador); galeria no `ImportacaoRevisaoScreen` (2026-11-03); crash do Excel corrigido com CSV nativo (2026-11-02).
- **Validação**: `ValidadorEscala` com 9 regras puras (5 bloqueantes + 4 avisos); horário vazio = aviso.
- **Horários de missa padrão** (2026-11-02/03): tabela `horario_missa`, `HorarioMissaRepository` (SQLite + Mock), preenchimento automático no pipeline, dropdown na revisão, UI completa de gerenciamento no `CoordenadorScreen` (HH:mm, validação, add/edit/excluir).
- **i18n** (2026-10-27): ~200+ strings em `strings.xml`, todas as telas em `stringResource()`.
- **Telemetria** (2026-10-27): Firebase Analytics + Crashlytics + App Check, `AnalyticsEvents`, `CrashlyticsHelper`.
- **Testes**: 5 suítes unitárias (ValidadorEscala, ExtratorEscalaRetry, MapeadorExtracaoJson, CsvInOut, SecurityAndValidation) + instrumentação (`CoordenadorLoginTest`, `ImportacaoCompletaTest`).
- **Refatoração** `EscalaDoDiaScreen` (2026-11-02): `ChurchAccordion` removeu ~150 linhas duplicadas.
- **Separação web/PWA em branch limpa** (2026-12-30): `feat/web-pwa-supabase-pr` a partir de `origin/main`; 44 arquivos (web + Supabase + docs), zero Android; Draft PR #3 aberto (`app/coordenador/page.jsx`, `lib/auth.js`, `lib/offline.js`, `jsconfig.json`, `supabase/migrations/006_fix_coordenador_igreja.sql`).
- **Migração 006 coordenador_igreja** (2026-12-30): `supabase/migrations/006_fix_coordenador_igreja_select.sql` — grant SELECT + RLS policy `coordenador_igreja_own_links`, idempotente, corrige 403 sem alterar 002-005; testada no Supabase de teste, não aplicada no real.
- **Correções painel coordenador (web)** (2026-12-30): `app/coordenador/page.jsx` — erro de vínculo de igreja exibido, edição de função, máscaras data/horário com rejeição por dígito, botão Adicionar desabilitado em linha inválida, validação em tempo real dos campos manuais.
- **Limpeza cache offline global** (2026-12-30): `lib/auth.js` — `limparSessaoPar` limpa todos os `escala_offline_*`.
- **Build e limpeza**: SSL do build resolvido (2026-10-22), TODO obsoleto removido, `CLAUDE.md` local, mocks movidos para `test/` (`MockScheduleRepository` em `main/`).
- **Auth coordenador (Etapa 2, Next.js + Supabase)**: login/logout com `@supabase/ssr`, auth-gate `middleware.js` em `/coordenador`, `CoordenadorGate` exige linha em `coordenadores`, `Nav` Entrar/Sair; build ✅. (2026-12-28; `lib/supabase.js`, `middleware.js`, `app/components/coordenador-gate.jsx`, `app/auth/login/page.jsx`, `app/auth/logout/route.jsx`, `app/coordenador/page.jsx`, `app/components/nav.jsx`).
- **Remoção acesso público (Etapa 2)**: deletados `supabase/policies/leitura_publica_escala.sql` e `supabase/policies/privilegios_anon.sql`; `anon` sem privilégios de leitura/escrita nas tabelas de escala. (2026-12-28).
- **Testes RLS (Etapa 1)**: `supabase/migrations/002_rls_apertado_testes.sql` reescrito com harness `test_results` + `registrar_resultado`; 40 casos aprovados no projeto de teste. (2026-12-28).
