# Lições — erros já resolvidos (causa → solução)

> Ler (rg por palavra-chave) antes de mexer em build, SSL, banco, bibliotecas nativas ou geração de planilhas. Uma lição = 1–3 linhas.

- **SSL no build/Git (Avast)**: o antivírus intercepta TLS com CA própria ("Avast Web/Mail Shield Root"). Gradle: importar a CA do Windows no truststore e apontar em `gradle.properties` (`org.gradle.jvmargs`). Git: `git config --global http.sslBackend schannel`.
- **Crash ao importar Excel**: `ClassNotFoundException java.awt.font.FontRenderContext` (`autoSizeColumn` do Apache POI usa AWT, ausente no Android). Usar CSV nativo; não colocar POI/AWT no fluxo do app.
- **Aviso/erro de 16 KB page size (Android 14+)**: libs nativas antigas não alinhadas. O ajuste `keepDebugSymbols` (2026-11-02) não bastou — o erro voltou no aparelho em 2026-11-04. Solução: `sqlcipher-android` 4.6.1 + NDK r28 + AndroidX atualizado.
- **Acentos quebrados na UI**: textos fixos no código; usar `stringResource()` / `context.getString()`.
- **NPE com `horario` nullable**: usar safe calls (`horario?.trim()`) em duplicatas/conflitos/chaves do `ValidadorEscala`.
- **`build.gradle.kts`**: renomear `versionCode/versionName` locais para não conflitar com o setter do DSL Android; cuidado com spread em `ProcessBuilder` e import de `java.time.LocalDate`.
