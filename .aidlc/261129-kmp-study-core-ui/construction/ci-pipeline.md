# Pipeline de CI — kmp-study-core-ui

Arquivo: `.github/workflows/kmp-ci.yml` (separado do `ci.yml` do Electron). Roda em `push` na `main` e em PR quando mudam `kmp/**`, `fixtures/parity/**`, o gerador das fixtures, `scripts/parity/**` ou o próprio arquivo.

| Job       | Faz                                                                                                                                  |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| `linux`   | Spotless, detekt, `allTests`, `koverVerify`, build do desktop; depois instala Node 22 e pnpm e roda `scripts/parity/reopen.ts`        |
| `windows` | testes de desktop (`core`, `data`, `ui`) e build do desktop sem instalador                                                           |
| `android` | testes de host, `assembleDebug`, compilação dos testes instrumentados de `data`; publica o APK de debug por 7 dias                    |

Novidades desta intent: o passo de reabertura no Electron (FR-16) e a compilação dos testes instrumentais de `data`. Cache do Gradle por `gradle/actions/setup-gradle` e do pnpm por `actions/setup-node`.

Validação: `actionlint` sem erros e os mesmos comandos rodados localmente. Primeira execução real (2026-11-28, push `0b9f8a9`): `CI (kmp)` verde nos jobs Linux, Android e Windows, e `CI` do Electron verde, sem ajustes.
