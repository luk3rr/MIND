# Build e testes — kmp-practice-notebook

Data: 2026-12-02 · Estratégia de testes: Standard (unidade e integração nas fronteiras dos Units, mais a verificação de aceitação das histórias).

## 1. Resultado da execução completa

Comando aprovado, rodado depois do último Unit de código (saída 0):

```
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) \
  && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

Também rodados à parte: `spotlessApply` e `:data:compileAndroidDeviceTest`.

| Parte | Resultado |
| --- | --- |
| Electron: lint (com cabeçalhos em 601 arquivos), formato, tipos | sem erros |
| Electron: Vitest | 156 arquivos, 1743 testes verdes (uma rodada teve um teste de interface instável sob carga; a repetição passou) |
| `kmp/`: Spotless, detekt | sem violações |
| `kmp/`: `allTests` (desktop e host Android) | `core` 159, `data` 52, `ui` 72 testes verdes |
| `kmp/`: `koverVerify` (mínimo 80%) | passa; 97,5% de linhas no agregado, `@Serializable` excluído |
| `kmp/`: `:androidApp:assembleDebug` | APK gerado |
| Reabertura no Electron (`reopen.ts`) | seis cópias: `practice-answer`, `notebook-cards`, `topics-run`, `workspaces-run` (das áreas novas) mais `rate-one-card` e `rate-undo-boundary` |
| CI | verde nos três jobs do `kmp/` e no Electron depois do push (T-8.5) |

## 2. Matriz de requisitos para testes

| Requisito | Evidência |
| --- | --- |
| FR-1 a FR-5 | `PracticeScenarioTest` (cenários `queue`, `answer` e `settings` gravados pelo TypeScript), `PracticeApiTest`, `PracticePerformanceTest` |
| FR-6, FR-7 | `PracticeScenarioTest` (`pretest` e `notebook`, com o JSON do card idêntico), `PretestAndNotebookTest` |
| FR-8 | `PracticeScenarioTest` (`topics`), `TopicsApiTest` |
| FR-9, FR-10 | `PracticeScenarioTest` (`workspaces`, com o esquema do banco criado), `WorkspacesApiTest`, `WorkspaceFilesTest` (arquivos reais, órfã, falha de pasta), `reopen.ts` abre os bancos criados |
| FR-11 | `PraticarModel` e `PretestModel` registram atividade (teste de interface); fonte `practice` no `PracticeApiTest` |
| FR-12 | `PracticeScreensTest`, `PracticeInputTest`, `PendingAndPretestScreensTest`, `NotebookAndTopicsScreensTest`, `WorkspacesScreenTest`; capturas aprovadas pelo autor (UNIT-6 e UNIT-7) |
| FR-13 | `ParityFixturesTest` decodifica os 23 arquivos novos de `contract/` |
| FR-14 | `tests/parity-fixtures.test.ts` (determinismo, esquema dos arquivos de cenário) |
| FR-15 | `kmp-ci.yml` (testes, fixtures e `reopen.ts`); execução real depende do push |
| FR-16 | manifesto do Android sem `INTERNET` (revisado); nenhuma tela nova usa rede |
| NFR-1 | `PracticePerformanceTest` (10 mil questões: próxima 23 ms, com redo 19 ms, misturada 20 ms, contagens 9 ms, responder menos de 1 ms); tablet real pendente |
| NFR-2 | `WritableStoreTest`, `WorkspacesApiTest` (falha no meio desfaz), `WorkspaceFilesTest` (transação do registro) |
| NFR-3 | `JsonCompare` com 1e-9 |
| NFR-4 | `koverVerify` |
| NFR-7 | `core` sem JVM; identificadores, relógio, fuso, normalização e arquivos por portas |
| NFR-8 | alvos de 48 dp nos testes de interface e capturas; tablet real pendente |
| NFR-10 | testes destrutivos em cópias temporárias; excluir workspace digitando o nome (`WorkspacesScreenTest`); pastas órfãs intactas (`WorkspaceFilesTest`) |

## 3. Segurança e privacidade

- Só grava em pasta marcada (`.mind-kmp-data`); a pasta do Electron é passada como protegida.
- O app novo nunca apaga pastas fora do registro (A6) nem pasta de workspace sem registro.
- Sem permissão de rede; fixtures só com conteúdo fictício.

## 4. Riscos e pendências

- Medição no tablet real (NFR-1, NFR-8) e latência da caneta: pendência humana.
- Filtros por tópico e material e a imagem das questões na tela de Praticar: BL-25 e R6.
- Em pasta ainda não marcada, criar, renomear e excluir workspace ficam ativos e o núcleo recusa com o aviso; a tela não sabe antes de abrir um workspace se a pasta é gravável.
