# Arquitetura — Escala Litúrgica

> Ler ao mudar estrutura, camadas ou o fluxo de importação.

## Objetivo

Aplicativo Android nativo (**Kotlin + Jetpack Compose**) para gerenciamento e consulta de escalas litúrgicas (Coroinhas, Acólitos e Cerimoniários) em múltiplas comunidades/igrejas.

### Arquitetura Geral

| Camada | Tecnologias / Responsabilidades |
|--------|----------------------------------|
| **UI** | Jetpack Compose (Material 3), NavigationBar (4 abas), ViewModels com StateFlow |
| **Persistência Local** | SQLite criptografado via **SQLCipher** (`DatabaseHelper`), asset `escala.db` pré-carregado |
| **Segurança** | Jetpack Security (`EncryptedSharedPreferences`), **PBKDF2** (210k iterações, salt 16 bytes), rate limiting (5 tentativas → 30 s bloqueio), `android:allowBackup="false"` |
| **Importação com IA** | Pipeline determinístico: Imagem → **Firebase AI Logic (Gemini 2.5 Flash)** → JSON estruturado → XLSX/CSV intermediário → **Validação pura** (`ValidadorEscala`) → Revisão humana → Merge transacional no SQLite |
| **Sincronização Cloud** | Firebase Firestore (publicar/baixar períodos por igreja), `versao_sync` para controle de concorrência |
| **Testes** | JUnit 4 + Kotlin Coroutines (`runBlocking`), 5 suítes cobrindo validação, extração, CSV, segurança, parsing JSON |

### Fluxo de Importação (Etapa A → B)

1. **Captura**: ML Kit Document Scanner (modo FULL, 1 página, JPEG)
2. **Pré-processamento**: `ImageResizer` (lado máx. 2048 px, JPEG 85%)
3. **Extração IA**: `ExtratorEscala` + `FirebaseAiLogicGeminiClient` (retry com backoff 2 s / 4 s para 503/UNAVAILABLE)
4. **Estruturação**: JSON → `LinhaEscala` → `XlsxGenerator` (auditoria) → `XlsxScheduleParser` → `ParsedToLinhaConverter`
5. **Validação**: `ValidadorEscala` (9 regras: 5 erros bloqueantes + 4 avisos)
6. **Revisão Humana**: `ImportacaoRevisaoScreen` (tabela editável, conflitos, seletor de igrejas, export CSV)
7. **Gravação**: `SqliteScheduleRepository.salvarEscala()` (MERGE atômico, UNIQUE `posto_id + data_servico`, substituição zera `pessoa_user_id`)

---

## Camada Web (PWA Next.js 14 + Supabase)

> Ler ao mudar estrutura, camadas ou o fluxo de importação do lado web.

### Objetivo
Aplicativo web progressivo (PWA) para consulta e gerenciamento de escalas litúrgicas, hospedado na Vercel e com backend Supabase.

| Camada | Tecnologias / Responsabilidades |
|--------|----------------------------------|
| **UI** | Next.js 14 App Router (`app/`), React 18, formulários e tabelas server/client components |
| **Backend / BaaS** | Supabase (PostgreSQL + Auth + RLS), Security Definer RPCs, `versao_sync` para concorrência |
| **Cliente Supabase** | `@supabase/supabase-js` + `@supabase/ssr` (`createServerClient`/`createBrowserClient`) |
| **Auth** | Gate de rota via `middleware.js` em `/coordenador`; `CoordenadorGate` exige linha própria em `coordenadores` |
| **Segurança** | RLS em `postos` e `escalacoes` vinculado à igreja do coordenador; `revoke all` em `paroquias` e `membro_paroquia` para `authenticated` |
| **Offline** | Cache por `par_id` em `localStorage` (`escala_offline_<parId>`) com banner "Exibindo dados offline" |
| **Testes** | Build de produção (`npm run build`) |

### Fluxo de sessão da paróquia
1. Usuário entra com código da paróquia via `ParoquiaGate`.
2. `garantirSessaoAnonima` cria sessão anônima; `salvarSessaoPar` grava `par_id` e `escala_device_id`.
3. `limparSessaoPar` limpa o cache offline ao trocar de código ou sair.

### Arquivos-chave
- `lib/supabase.js` — cliente Supabase
- `lib/auth.js` — `limparSessaoPar`, `salvarSessaoPar`, `garantirSessaoAnonima`
- `lib/datas.js` — `formatarDataBR`, `hojeISO`, `parseDataBRParaISO`
- `lib/offline.js` — `salvarCacheOffline`, `lerCacheOffline`, `limparCacheOffline`, `formatarSalvoEm`
- `middleware.js` — auth-gate SSR em `/coordenador`
- `app/coordenador/page.jsx` — login, importação CSV com prévia, salvamento de rascunho
- `app/escala/page.jsx` — consulta, busca, destaque da próxima, cache offline
- `app/calendario/page.jsx` — calendário mensal, filtro por função, agrupamento por mês
- `app/components/paroquia-gate.jsx` — gate de entrada com código da paróquia
- `app/components/nav.jsx` — navegação com Entrar/Sair por perfil
- `supabase/migrations/004_rls_pares.sql` — políticas RLS de postos/escalacoes
- `supabase/migrations/005_escala_multipla.sql` — suporte a múltiplas pessoas, horário, publicação atômica
