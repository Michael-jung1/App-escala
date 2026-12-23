# PROGRESSO — Escala Litúrgica (Android, Kotlin + Compose)

> Atualizado: 2026-11-05 · Última sessão de código: 2026-11-05 (correção de 4 bugs)
> Este arquivo guarda SÓ o estado vivo (máx. 60 linhas). Todo o resto está em `docs/` e `licoes.md`.

## Estado
- App funcional, build e testes unitários passando; UI com 4 abas (Minha Escala, Escala do Dia, Importar, Coordenador).
- Importação por Excel/CSV, PDF e foto (OCR local), com validação, revisão humana e gravação transacional.
- Banco SQLCipher 4.6.1 (compatível com 16 KB page size no Android 14+).

## Em andamento
- Nenhum item registrado.

## Pendências
- Nenhuma tarefa aprovada pendente. Ideias e sugestões em `docs/backlog.md`.

## Próximos 3 passos
- A definir com o usuário.

## Bloqueios / riscos
- Nenhum registrado.

## Onde está cada coisa (ler só quando a tarefa tocar o assunto)
| Arquivo | Conteúdo | Quando ler |
|---|---|---|
| `CLAUDE.md` | comandos de build/teste, SSL, estrutura de pastas | já carregado |
| `docs/arquitetura.md` | stack, camadas, fluxo de importação | ao mudar estrutura ou fluxo |
| `docs/decisoes.md` | o que foi decidido e por quê (inclui o que NÃO fazer) | antes de mudar algo decidido |
| `docs/concluido.md` | inventário de funcionalidades prontas | para saber se algo já existe |
| `licoes.md` | erros resolvidos: causa → solução | antes de mexer em build, SSL, banco, libs nativas |
| `docs/mapa-codigo.md` | arquivo → classes/funções + linhas (gerado por script) | para localizar código sem varrer |
| `docs/historico.md` | log por data (só anexar no fim) | só sob pedido; usar `tail` |
| `docs/backlog.md` | ideias não aprovadas | ao planejar |

## Histórico
### 2026-11-05
- **Bug 1 & 4**: Horários de missa não fornecidos na importação / Horários fixos não cadastrados
  - `ImportarEscalaScreen.kt`: Passado `SqliteHorarioMissaRepository(context)` no factory do ViewModel
  - `DatabaseHelper.kt`: Adicionada chamada a `inserirHorariosPadraoExemplo` em `obterOuCriarIgreja` (importação) e `criarIgreja`
  - Adicionada sobrecarga `inserirHorariosPadraoExemplo(db, igrejaId)` para uso em transação
- **Bug 2**: Crash ao selecionar foto para importação (OCR)
  - `OcrLocal.kt`: `carregarBitmapComExif` agora lê stream uma única vez em byte array (evita falha em ContentProviders que não permitem reabrir stream)
- **Bug 3**: Chave do coordenador mostra hash PBKDF2 na lista de acessos
  - `CoordenadorScreen.kt:1440`: Trocado `startsWith("pbkdf2:")` por `SecurityUtils.isHash(chaveAcesso.trim())` para detecção robusta
- Build e testes unitários (28 testes) passando
