## Contexto enxuto (App-escala)
- Código em `app\src`. Localizar via `docs\mapa-codigo.md` e ler só o intervalo necessário.
- Build: `.\gradlew assembleDebug -q --console=plain 2>&1 | Select-Object -Last 40`
- Teste: `.\gradlew :app:testDebugUnitTest --tests "<Classe>" -q --console=plain 2>&1 | Select-Object -Last 40`
- Telas gigantes (CoordenadorScreen, ImportacaoRevisaoScreen, EscalaDoDiaScreen, DatabaseHelper, MinhaEscalaScreen): ler por intervalo; ao mexer nelas, propor dividir por seção.
- Nomes de classes e arquivos em português, seguindo o padrão atual (ValidadorEscala, ExtratorEscala).
- Gradle, AndroidManifest e criptografia só com plano aprovado (regra global).
