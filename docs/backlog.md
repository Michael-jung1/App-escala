# Backlog — ideias e sugestões (NÃO aprovadas)

> Nada aqui está comprometido. Item aprovado sobe para `progresso.md`; item feito vai para `docs/concluido.md`.

- Dividir as telas gigantes por seção, uma por vez, com build e teste a cada passo: `CoordenadorScreen.kt` (2.831 linhas; o composable principal ocupa ~1.930), `ImportacaoRevisaoScreen.kt` (1.391), `DatabaseHelper.kt` (1.344), `EscalaDoDiaScreen.kt` (1.059), `MinhaEscalaScreen.kt` (940).
- Atualizar o `README.md`: ainda cita SHA-256, SQLite sem criptografia e `GEMINI_API_KEY` no BuildConfig, mas o projeto usa PBKDF2 210k, SQLCipher e Firebase AI Logic sem chave no binário.
