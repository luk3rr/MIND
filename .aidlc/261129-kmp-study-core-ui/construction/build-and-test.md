# Build e testes — kmp-study-core-ui

Data: 2026-11-30 · Estratégia de testes: Standard (unidade e integração nas fronteiras dos Units, mais a verificação de aceitação das histórias).

## 1. Resultado da execução completa

Comando aprovado, rodado depois do último Unit (saída 0):

```
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) \
  && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

Também rodados por mim: `spotlessApply` e `:data:compileAndroidDeviceTest`.

| Parte                                                  | Resultado                                                                      |
| ------------------------------------------------------ | ------------------------------------------------------------------------------ |
| Electron: lint (com cabeçalhos), formato, tipos        | sem erros                                                                      |
| Electron: Vitest                                       | 156 arquivos, 1715 testes verdes                                               |
| `kmp/`: Spotless, detekt                               | sem violações                                                                  |
| `kmp/`: `allTests` (desktop)                           | `core` 125, `data` 37, `ui` 38 testes verdes                                   |
| `kmp/`: `koverVerify` (mínimo 80%)                     | passa; 97,6% de linhas no agregado, `@Serializable` excluído                   |
| `kmp/`: `:androidApp:assembleDebug`                    | APK gerado                                                                     |
| Reabertura no Electron (`reopen.ts`)                   | `rate-one-card` e `rate-undo-boundary` abrem no núcleo do Electron            |

## 2. Matriz de requisitos para testes

| Requisito       | Evidência                                                                                                                   |
| --------------- | --------------------------------------------------------------------------------------------------------------------------- |
| FR-1, NFR-2     | `WritableStoreTest` (marca da pasta, `FOLDER_NOT_CLAIMED`, `WRITER_ACTIVE`, rollback); `MindAppTest` (pasta protegida)       |
| FR-2            | `WritableStoreTest` (pragmas, migrações); `reopen.ts` abre as cópias gravadas pelo Kotlin                                   |
| FR-3, FR-4, FR-6, FR-7 | `StudyScenarioTest` repete `rate-undo`, `settings`, `queue` gravados pelo TypeScript (respostas e linhas do banco)     |
| FR-5            | `StudyScenarioTest` (`queue`); `QueuePerformanceTest`                                                                        |
| FR-8, FR-9      | `TimeScenarioTest` (`time.json`), testes do `TimeEngine` e do relatório no `core`                                           |
| FR-10           | `TimeEngine` (blur) no `core`; `windowFocus` ligado à janela; sem teste automatizado de segundo plano (ver riscos)         |
| FR-11           | `StudyScenarioTest`/cenário `stats.json` com tolerância 1e-9                                                                 |
| FR-12, NFR-8    | `MindAppTest`, `StudySessionTest`, `TimeAndStatsTest`; capturas no desktop e no emulador, aprovadas pelo autor              |
| FR-13           | decodificação e erros nos testes do `core` (31 códigos mantidos)                                                            |
| FR-14           | `tests/parity-fixtures.test.ts` (duas execuções iguais) e `scripts/make-parity-fixtures.ts`                                  |
| FR-15, NFR-6    | `OfflineImagesTest`; manifesto sem `INTERNET`; fixtures fictícias                                                            |
| FR-16           | `kmp-ci.yml` com o passo `reopen.ts`; `actionlint` sem erros; a primeira execução real depende do `git push`                |
| NFR-1           | `QueuePerformanceTest` (10 mil cards: hoje 18 ms, próximo 7 ms, avaliar menos de 1 ms); no tablet real, pendente           |
| NFR-3           | `JsonCompare` com 1e-9                                                                                                       |
| NFR-4           | `koverVerify`                                                                                                                |
| NFR-5           | nenhuma dependência nova de licença incompatível                                                                             |
| NFR-7           | `core` sem JVM; relógio, fuso e arquivos por portas                                                                          |
| NFR-9           | Spotless e detekt na verificação                                                                                             |
| NFR-10          | testes do `TimeEngine` com relógio fixo (flush a cada 30 s)                                                                  |

## 3. Segurança e privacidade

- O app só grava em pasta marcada (`.mind-kmp-data`); a pasta do Electron é passada como protegida.
- Sem permissão de rede no Android; imagens remotas de card não são buscadas.
- Fixtures só com conteúdo fictício; dados reais só em cópia fora do repositório.

## 4. Riscos e pendências

- Medição no tablet real (NFR-1 e NFR-8) e latência da caneta (T-8.6 da R2): pendência humana, o aparelho ainda não chegou.
- Pausa por perda de foco no Android sem teste automatizado no emulador; verificar à mão no tablet.
- A primeira execução da CI depende do `git push` do autor; o passo do Windows (`sdkmanager.bat`) pode precisar de ajuste.
