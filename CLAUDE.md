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