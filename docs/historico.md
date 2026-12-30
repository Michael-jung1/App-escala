# Histórico por data — Escala Litúrgica

> Só anexar no FIM (um bloco `### AAAA-MM-DD` por sessão, até 8 linhas). Não ler inteiro: usar `tail`/rg.

### 2026-10-22
- **Correção build.gradle.kts**: Fixados erros de compilação (ProcessBuilder spread operator, import java.time.LocalDate, renomeação versionCode/versionName para evitar conflito com setter do Android DSL)
- **Build/SSL validado**: `./gradlew :app:testDebugUnitTest` ✅ e `./gradlew :app:assembleDebug` ✅
- **Limpeza código**: Removido TODO obsoleto em `CadastroRepository.kt:43-44`, movidos mocks para `test/`, adicionado `MockScheduleRepository` em `main/`, criado `CLAUDE.md` local

### 2026-10-24
- **ETAPA 1B CONCLUÍDA**: Pipeline completo de importação de arquivos Excel/CSV com 3 layouts suportados:
  - **Novos parsers criados**:
    - `DetectorDeLayout.kt` — Classificador com 3 formatos (MATRIZ_MULTI_DATA, MATRIZ_CURTA, LISTA_SIMPLES) via heurísticas de cabeçalho
    - `ResolvedorDatas.kt` — Resolvedor puro: "Domingo 04" + mês/ano → LocalDate + validação dia da semana; sem mês/ano → candidatos ±2 meses marcados como inferidos
    - `ClassificadorCelula.kt` — 4 tipos especiais: `POSTO_SEM_USO` (-/—/vago), `VAGO` (vago), `A_DEFINIR` (a definir/TBD/?), `NORMAL` (nome) — cria `LinhaEscala` com `Confianca.BAIXA` apropriada
    - `NormalizadorFuncoes.kt` — 20+ mapeamentos canônicos, Levenshtein para sugestões, alinhamento com funções do banco, detecção de postos repetidos (ex: "Sineta 1", "Sineta 2") + horários distintos
    - `AnalisadorImportacaoParcial.kt` — Diff sem tocar DB: novos/atuais/removidos/substituições, preview antes do commit
    - `ProcessadorGradeEscala.kt` — Orquestrador principal: grade bruta → metadados → datas → funções → células → `ResultadoProcessamentoGrade` (Sucesso / PrecisaMetadados / Erro)
  - **Nova tela Compose**: `ComplementoMetadadosScreen.kt` — UI para preencher igreja (lista cadastradas), mês/ano, horários por data, coordenadores; pré-preenche inferidos com badges visuais
  - **Integração ViewModel/UI**: `ImportacaoViewModel.processarArquivoImportado()` reescrito com novo pipeline; `ImportacaoRevisaoScreen` adiciona branch `ComplementandoMetadados`
  - **Cores tema**: `getWarningColor()` adicionado em `Color.kt` para badges "inferido — confirme"
  - **Build validado**: `./gradlew :app:compileDebugKotlin` ✅, `./gradlew :app:testDebugUnitTest` ✅, `./gradlew :app:assembleDebug` ✅

### 2026-10-25
- **ETAPA 2 — OCR Local (base)**: Base do OCR on-device com ML Kit Text Recognition v19.0.0 (bundled, offline)
  - **Dependências**: Adicionado `play-services-mlkit-text-recognition` no `libs.versions.toml` + `build.gradle.kts`
  - **Novos arquivos criados**:
    - `importacao/captura/OcrLocal.kt` — Processa Uri/Bitmap, corrige rotação EXIF, reusa lógica ImageResizer (2048px, JPEG 85%), roda TextRecognizer latino, retorna `List<CaixaTexto>` com boundingBox + confiança heurística (BAIXA: vazio/símbolos/<2 chars; MEDIA: resto)
    - `importacao/captura/ReconstrutorDeGrade.kt` — Clustering vertical (linhas, tolerância 2.5%) + horizontal (colunas, 3%) → `GradeEscala(grade: List<List<String>>, celulasIncertas: Set<Rect>)`
  - **Pipeline**: Caixas OCR → ReconstrutorDeGrade → GradeEscala → (futuro) GradeParaXlsx → XlsxScheduleParser → ProcessadorGradeEscala (mesmo pipeline Etapa 1B)
  - **Confiança**: `celulasIncertas` será propagada para `LinhaEscala.confianca` MEDIA/BAIXA na tela de revisão
  - **PDF**: Preparado para `PdfRenderer` (~2x DPI), máx 10 páginas, mescla resultados
  - **R8/APK**: Regras necessárias para ML Kit; aumento estimado ~+15-20 MB no APK final
  - **Build**: `./gradlew :app:compileDebugKotlin` ✅

### 2026-10-26
- **ETAPA 2 — OCR Local (integração completa)**: Integração do OCR local no pipeline principal de importação
  - **EscalaDocumentManager**: Novos métodos privados `processarImagemComOcrLocal()`, `processarPdfParaGrade()`, `processarExcelParaGrade()`, `processarCsvOuTextoParaGrade()` — todos retornando `ResultadoProcessamentoGrade` diretamente
  - **ProcessadorGradeEscala**: Novo método `processarComGradeEscala(GradeEscala, ...)` que propaga `celulasIncertas` → `LinhaEscala.confianca` (reduz ALTA→MEDIA, mantém MEDIA/BAIXA); sobrecarga `processarComMetadadosConfirmados` com parâmetro `celulasIncertas`
  - **ImportacaoViewModel.processarImagemCapturada()**: Reescrito para usar `EscalaDocumentManager.processarParaGrade()` (OCR local) em vez de `ExtratorEscala` + Gemini; estado `Processando("Executando OCR local...")`
  - **PDF suportado**: `PdfRenderer` renderiza até 10 páginas em ~2x DPI (144 DPI), mescla caixas de texto, reconstrói grade única
  - **Build e testes**: `compileDebugKotlin` ✅, `testDebugUnitTest` ✅, `assembleDebug` ✅ (APK gerado em `app/build/outputs/apk/debug/`)

### 2026-10-27
- **Item 3 — Internacionalização (i18n) CONCLUÍDA**: ~200+ strings adicionadas ao `strings.xml` cobrindo todas as telas (MinhaEscala, EscalaDoDia, Coordenador, ImportarEscala, ImportacaoRevisao, ComplementoMetadados, CalendarioMensal). Conversão completa para `stringResource()` / `context.getString()` em composables e suspend contexts. Correção de duplicatas e imports. Build e testes passando ✅
- **Item 4 — Métricas/Telemetria (Firebase Analytics / Crashlytics) CONCLUÍDA**:
  - Dependências: `firebase-analytics-ktx:22.0.2`, `firebase-crashlytics-ktx:19.3.0`, plugin Crashlytics Gradle 3.0.1
  - `EscalaApplication.kt`: inicialização de Analytics, Crashlytics, App Check
  - `AnalyticsEvents.kt`: helper centralizado com eventos tipados (importação, OCR, sync, coordenador, escala, busca) e parâmetros consistentes
  - `CrashlyticsHelper.kt`: helper para exceções não-fatais, logs customizados, handler de corrotinas
  - Build e testes passando ✅
- **Testes de Instrumentação (UI) CONCLUÍDOS**:
  - `CoordenadorLoginTest.kt`: primeiro acesso, geração de chave, lock screen, rate limiting (5 tentativas → 30s)
  - `ImportacaoCompletaTest.kt`: seleção formato, revisão (adicionar/preencher linhas), confirmação, complemento metadados
  - Dependências: `androidx.test:core/rules/runner 1.6.0`, `espresso-core/intents 3.6.1`, `compose-ui-test-junit4 1.7.6`, `mockito-kotlin 5.1.0`
  - Build e testes passando ✅
- **Backend Proxy para Gemini — DECISÃO: NÃO IMPLEMENTAR**:
  - Análise de custo/benefício: Firebase AI Logic (Vertex AI) já atende segurança sem API key no cliente
  - Autenticação via App Check + Firebase Auth + restrição SHA-1/package name no GCP
  - Proxy exigiria Cloud Run/Functions + Secret Manager + Vertex AI (custo além do free tier diário)
  - Arquitetura atual roda 100% no free tier do Firebase, sem infra extra para manter

### 2026-11-04
- **Migração SQLCipher 4.6.1 para compatibilidade 16KB page size (Android 14+)** — **CONCLUÍDA**:
  - **Causa raiz**: APK instalado no device (RXCX40APAVK) falhou com erro `Failed to extract native library: libsqlcipher.so, libdatastore_shared_counter.so, libandroidx.graphics.path.so not 16KB page aligned`. As bibliotecas nativas do SQLCipher 4.5.4 e AndroidX antigos não têm alinhamento ELF 0x4000 (16KB) exigido pelo Android 14+.
  - **Solução**: Migração completa para SQLCipher 4.6.1+ (`net.zetetic:sqlcipher-android`) que inclui `.so` alinhados a 16KB + NDK r28 (default 16KB) + AndroidX atualizados (Compose BOM 2025.08.00).
  - **Arquivos alterados**:
    - `gradle/libs.versions.toml`: `sqlcipher = "4.6.1"`, artifact `net.zetetic:sqlcipher-android`
    - `settings.gradle.kts`: Removido `maven { url = uri("https://zetetic.net/maven/") }`
    - `app/build.gradle.kts`: Removido `packagingOptions.jniLibs`, adicionado `ndkVersion = "28.0.12433566"`
    - `app/src/main/AndroidManifest.xml`: Removido `android:extractNativeLibs="false"`
    - `app/src/main/java/com/aistudio/escala/data/DatabaseHelper.kt`: Imports `net.zetetic.database.sqlcipher.*`, `System.loadLibrary("sqlcipher")`, `openOrCreateDatabase(path, password, factory, errorHandler)` (4 args), `execSQL` em vez de `rawExecSQL`, propriedades `writableDatabase`/`readableDatabase` com `override`
    - `app/src/main/java/com/aistudio/escala/EscalaApplication.kt`: `SQLiteDatabase.loadLibs(context)` → `System.loadLibrary("sqlcipher")`
    - `app/proguard-rules.pro`: Keep rules para `net.zetetic.database.sqlcipher.**` e `com.zetetic.**`
  - **Validado**: `./gradlew clean assembleDebug` ✅, `./gradlew :app:testDebugUnitTest` ✅, build sem warnings de 16KB page size
- **Parte 5 — Horário de missa padrão por igreja (backend + UI revisão)**:
  - **DatabaseHelper.kt**: Migração v4 cria tabela `horario_missa` (igreja_id, dia_semana, horario, ativo) + índices + métodos CRUD (`listarHorariosMissaPorIgreja`, `listarHorariosMissa`, `salvarHorarioMissa`, `removerHorarioMissa`, `limparHorariosMissaIgreja`, `inserirHorariosPadraoExemplo`)
  - **HorarioMissaRepository.kt**: Interface + `SqliteHorarioMissaRepository` (wraps DatabaseHelper) + `MockHorarioMissaRepository` (em memória para testes)
  - **ModelosImportacao.kt**: `LinhaEscala.horario` → `String?` nullable
  - **ValidadorEscala.kt**: `validarHorario` aceita null/blank = AVISO (não ERRO); corrigidos NPEs com `horario?.trim()` nas detecções de duplicata e conflito; `gerarChaveDuplicata` usa safe calls
  - **ProcessadorGradeEscala.kt**: `processarComHorariosPadrao()` + `processarComMetadadosConfirmados()` + `processarComGradeEscala()` com `horariosPadraoPorDia` map; `converterLinhasDados` aceita parâmetro opcional
  - **EscalaDocumentManager.kt**: `processarParaGrade` e `processarComMetadadosConfirmados` propagam `horarioMissaRepo` + `igrejaId`
  - **ImportacaoViewModel.kt**: Construtor com `horarioMissaRepository`; `obterIgrejaIdPorNome`; processamento em duas passagens (metadados → grade); `processarImagemCapturada`, `processarArquivoImportado`, `confirmarMetadados`, `continuarComMetadadosConfirmados` atualizados
  - **ImportacaoRevisaoScreen.kt**: `ItemLinhaEscalaCard` com dropdown: "(Sem horário / A definir)" + horários padrão da igreja (por dia da semana da linha) + "Outro horário..." (campo texto livre)
  - **XlsxGenerator.kt**, **CsvWriter.kt**, **NormalizadorFuncoes.kt**, **SqliteScheduleRepository.kt**: Correções para `horario` nullable (fallback "00:00" ou `?: ""`)
  - **ValidadorEscalaTest.kt**: Atualizado — vazio = AVISO, não ERRO
  - **Build e testes**: ✅ passando
  - **Iniciado UI gerenciamento em CoordenadorScreen**: Strings adicionadas, seção "Horários de Missa" no dashboard (card com lista por dia da semana, botões editar/excluir por horário, botão "Inserir exemplos"), estado (`showingHorarioMissa`, `horariosMissa`, `isLoadingHorarios`, etc.), funções (`loadHorariosMissa`, `saveHorarioMissa`, `removeHorarioMissa`, `insertDefaultHorarios`, `openAddHorarioDialog`, `openEditHorarioDialog`), LaunchedEffect para carregar ao mudar igreja. **Diálogo add/edit com problema de encoding (acentos no comentário)** — a ser resolvido na próxima sessão.

### 2026-12-27
- **Novo projeto web aprovado**: Next.js (App Router) PWA + Supabase (PostgreSQL + Auth + RLS), hospedado na Vercel, tudo free. App Android mantido como referência.
- **Entrega 1 infra-supabase iniciada**: `supabase/schema.sql` (tabelas + RLS, status rascunho/publicado, cadastro pessoas ID fixo, tentativas_acesso), `supabase/rpc/validar_codigo_paroquia.sql` (valida bcrypt, limita tentativas), `lib/supabase.ts`, `package.json`, `docs/STATUS.md`.
- Pendente: aplicar schema/RPC no Supabase e criar `.env.local` manualmente.

### 2026-12-28
- **Etapa 2 concluída (Next.js PWA + Supabase Auth)**: login/logout coordenador com `@supabase/ssr`, auth-gate `middleware.js` em `/coordenador`, `CoordenadorGate` exige linha em `coordenadores`, `Nav` Entrar/Sair; políticas públicas removidas; build ✅.
- **Correção bug login**: `signInWithPassword` agora envia chave `password` (não `senha`); build ✅.
- **Testes RLS reescritos**: `002_rls_apertado_testes.sql` com harness `test_results`; 40 casos aprovados no projeto de teste.
- Pendente: primeiro admin criado pelo piloto e vinculado a igrejas em `coordenador_igreja`.

### 2026-12-30
- **Separação web/PWA em branch limpa**: `feat/web-pwa-supabase-pr` a partir de `origin/main`; 44 arquivos (web + Supabase + docs), zero Android; Draft PR #3 aberto.
- **Etapa 2 concluída (até `f906ca46`)**: auth coordenador (login/logout `@supabase/ssr`, auth-gate `middleware.js` em `/coordenador`, `CoordenadorGate`, `Nav` Entrar/Sair) + fluxo de importação CSV com prévia, criação de período rascunho, validação de campos em tempo real e publicação atômica; build ✅.
- **Migração 006 criada e testada**: `supabase/migrations/006_fix_coordenador_igreja_select.sql` — grant SELECT + RLS policy `coordenador_igreja_own_links`, idempotente, corrige 403 sem alterar 002-005; testada no Supabase de teste, não aplicada no real.
- **Correções painel coordenador**: `app/coordenador/page.jsx` — erro de vínculo de igreja exibido, edição de função, máscaras data/horário com rejeição por dígito, botão Adicionar desabilitado em linha inválida, validação em tempo real dos campos manuais.
- **Limpeza cache offline global**: `lib/auth.js` — `limparSessaoPar` limpa todos os `escala_offline_*`.
