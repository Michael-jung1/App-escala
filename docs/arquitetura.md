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
