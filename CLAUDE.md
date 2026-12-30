# CLAUDE.md — Escala Litúrgica (Android)

> Configuração local do projeto para Claude Code.

## Comandos Úteis

```bash
# Build debug (gera APK em app/build/outputs/apk/debug/)
./gradlew assembleDebug

# Rodar testes unitários
./gradlew :app:testDebugUnitTest

# Limpar build
./gradlew clean

# Ver dependências
./gradlew :app:dependencies --configuration debugRuntimeClasspath

# signingReport (SHA-1 debug/release para Google Cloud Console)
./gradlew signingReport

# Ver tarefas disponíveis
./gradlew tasks
```

## Configuração SSL (Importante)

O build requer truststore customizado devido ao Avast Antivirus fazer MITM TLS.
Configurado em `gradle.properties`:

```properties
org.gradle.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=512m -XX:+UseParallelGC -Djavax.net.ssl.trustStore=C:/Users/jungm/.gradle/cacerts-no-spaces.jks -Djavax.net.ssl.trustStorePassword=changeit -Djavax.net.ssl.trustStoreType=JKS
```

## Estrutura Principal

```
app/src/main/java/com/aistudio/escala/
├── data/                    # DatabaseHelper, SqlCipher setup
├── importacao/
│   ├── captura/             # ImageResizer (ML Kit Document Scanner)
│   ├── conversor/           # XlsxGenerator, ParsedToLinhaConverter
│   ├── dados/               # LinhaEscala, ScheduleRepository, CadastroRepository
│   ├── extracao/            # ExtratorEscala, FirebaseAiLogicGeminiClient
│   ├── parser/              # XlsxScheduleParser, CsvReader/Writer
│   ├── repositorio/         # SqliteScheduleRepository, SqliteCadastroRepository
│   ├── ui/                  # ImportacaoViewModel, ImportacaoRevisaoScreen
│   └── validacao/           # ValidadorEscala (9 regras)
├── parser/                  # Parser XLSX genérico
└── ui/                      # MainActivity, CoordenadorScreen, etc.
```

## Testes

```bash
# Rodar todos os testes
./gradlew :app:testDebugUnitTest

# Suítes principais:
# - ValidadorEscalaTest (9 regras de validação)
# - ExtratorEscalaRetryTest (retry/backoff, categorização erros)
# - MapeadorExtracaoJsonTest (JSON fences, nulos, malformado)
# - CsvInOutTest (ida/volta UTF-8 BOM)
# - SecurityAndValidationTest (hash PBKDF2, verify, lockout, sanitização)
```

## Decisões Técnicas

| Item | Decisão |
|------|---------|
| **Banco** | SQLCipher + asset `escala.db` pré-carregado |
| **Auth** | PBKDF2 210k iterações, salt 16 bytes, rate limit 5/30s |
| **IA** | Firebase AI Logic (Vertex AI) — Gemini 2.5 Flash, sem API key no cliente |
| **Sync** | Firestore com `versao_sync` para concorrência |
| **Validação** | Pura (sem I/O), 5 erros bloqueantes + 4 avisos |

## Mocks para Testes

- `ExemploCadastroRepository` → `app/src/test/.../dados/`
- `ExemploScheduleRepository` → `app/src/test/.../dados/`
- `MockScheduleRepository` → `app/src/main/.../dados/ScheduleRepository.kt` (default para ViewModel)

---

## Web (Next.js + Supabase)

> Configuração do lado web da PWA Escala Litúrgica. As regras Android acima continuam valendo intocadas.

### Comandos úteis

```bash
# Servidor de desenvolvimento
npm run dev

# Build de produção (gera .next/)
npm run build

# Limpar build
rm -rf .next
```

> ⚠️ Nunca edite Gradle, AndroidManifest.xml nem código de criptografia do app Android sem plano aprovado. Nunca rode `npm install/ci` nem mexa em `package.json`, `package-lock.json` ou `node_modules` sem pedido.

### Estrutura principal

```
app/                    # App Router Next.js 14
├── escala/             # Consulta de escala (busca, destaque, offline)
├── calendario/         # Calendário mensal (filtro por função)
├── coordenador/        # Painel do coordenador (login, CSV, rascunho)
├── components/         # ParoquiaGate, Nav
├── auth/               # Login, logout
└── layout.jsx / page.jsx
middleware.js           # Auth-gate SSR em /coordenador (raiz do projeto, fora de app/)
lib/                    # Utilitários
├── supabase.js         # Cliente Supabase
├── auth.js             # Sessão da paróquia (limparSessaoPar, etc.)
├── datas.js            # formatarDataBR, hojeISO, parseDataBRParaISO
└── offline.js          # Cache offline por par_id em localStorage
supabase/               # SQL
├── schema.sql          # Tabelas + RLS base
├── rpc/                # RPCs (validar_codigo_paroquia)
└── migrations/         # 002 → 005
```

### Decisões técnicas

| Item | Decisão |
|------|---------|
| **Router** | Next.js 14 App Router (`app/`) |
| **Banco** | Supabase PostgreSQL + pgcrypto + RLS + Security Definer RPCs |
| **Auth** | `@supabase/ssr` com `getAll`/`setAll` cookie API |
| **Offline** | `localStorage` por `par_id` com chave `escala_offline_<parId>` |
| **Segurança** | RLS vinculada à igreja do coordenador; `revoke all` em `paroquias` e `membro_paroquia` para `authenticated` |

### Regras
- `.env.local` não é commitado (segredo).
- `NEXT_PUBLIC_*` são públicas no build.
- Não aplicar SQL no Supabase de teste sem aprovação explícita do piloto.
- Não comitar/push sem pedido explícito do usuário.
- Mensagens de commit em Conventional Commits em português.