# Decisões — Escala Litúrgica

> Ler antes de mudar algo já decidido (inclui o que foi decidido NÃO fazer). Buscar por palavra-chave com rg.

## Decisões de arquitetura

| Decisão | Justificativa |
|---------|---------------|
| **SQLCipher + asset pré-carregado** | Offline-first, zero config usuário, dados sensíveis criptografados em repouso |
| **PBKDF2 210k iterações** | OWASP 2023 recomenda ≥ 210k para PBKDF2-HMAC-SHA256 |
| **Validação pura (sem I/O)** | Testável, determinística, reutilizável na UI e no backend futuro |
| **MERGE não REPLACE no SQLite** | Preserva histórico de meses anteriores, suporta re-importação incremental |
| **Posto = Função + Horário (se múltiplos)** | Evita colisão de UNIQUE `posto_id + data_servico` quando mesma função tem horários diferentes |
| **Firebase AI Logic (Vertex AI)** | Chave restringida por SHA-1 + package name no Google Cloud Console; sem `GEMINI_API_KEY` no BuildConfig |

## Decisões de produto e implementação (com data)
- **2026-10-26 — OCR local por padrão para imagens** (ML Kit, offline), no lugar do Gemini; PDF via `PdfRenderer` (máx. 10 páginas, ~2x DPI), mesmo pipeline da importação de arquivos.
- **2026-10-27 — NÃO implementar backend proxy para o Gemini.** Firebase AI Logic (Vertex AI) já evita chave no binário (App Check + Firebase Auth + restrição SHA-1/package no Google Cloud); proxy exigiria Cloud Run/Functions + Secret Manager, saindo do free tier.
- **2026-11-02 — Importação gera CSV nativo (`gerarCsvNoCache()`), não XLSX intermediário.** Apache POI depende de AWT, indisponível no Android. `XlsxGenerator` fica fora do fluxo de importação.
- **2026-11-02 — Horário vazio na validação = AVISO, não ERRO.** Pipeline preenche o horário padrão da igreja por dia da semana só quando há exatamente 1; com vários ou nenhum, deixa `null`.
- **2026-11-03 — Horários padrão só para igrejas conhecidas, sem fallback genérico** (São José: Dom 09:00; Perpétuo Socorro: Dom 07:30, Qua 19:30; Sagrado: Sáb 19:00, Dom 19:00). Igreja nova: o coordenador cadastra pela UI.
- **2026-11-03 — Galeria na revisão aceita várias imagens, mas processa só a primeira** (evita concorrência).
- **2026-11-04 — SQLCipher migrado para `net.zetetic:sqlcipher-android:4.6.1` + NDK r28** (libs nativas alinhadas a 16 KB, exigência do Android 14+).
- **2026-12-28 — Auth coordenador com Supabase Auth + RLS (Next.js PWA):** `@supabase/ssr` para `createServerClient`/`createBrowserClient`; `middleware.js` (raiz) auth-gate em `/coordenador`; `CoordenadorGate` exige linha própria em `coordenadores`; login via `signInWithPassword` (chave `password`, não `senha`). Políticas públicas de leitura/escrita removidas (`leitura_publica_escala.sql`, `privilegios_anon.sql`).
- **2026-12-30 — Migração idempotente 006 em vez de editar 002-005:** o `grant SELECT` em `coordenador_igreja` para `authenticated` faltava em 002 (aparece em 003, ordem dependente); criando 006 separada, sem reescrever migrações já aplicadas, e aplicando em produção após 005.
- **2026-12-30 — Ordem de migrações para produção:** schema.sql → rpc/validar_codigo_paroquia.sql → 002 → 003 → 004_rls_pares.sql → 005_escala_multipla.sql → 006_fix_coordenador_igreja.sql.
