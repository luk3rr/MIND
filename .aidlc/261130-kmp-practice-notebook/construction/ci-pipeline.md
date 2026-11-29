# Pipeline de CI — kmp-practice-notebook

Arquivo: `.github/workflows/kmp-ci.yml` (criado na R4, sem mudanças nesta intent). Roda em `push` na `main` e em PR quando mudam `kmp/**`, `fixtures/parity/**`, `scripts/make-parity-fixtures.ts`, `scripts/parity/**` ou o próprio arquivo.

Esta intent não precisou mexer no pipeline: os novos testes (`allTests`), as novas fixtures (`fixtures/parity/practice` e `db/practice`, cobertas pelo filtro de caminhos) e a reabertura no Electron (`reopen.ts`, que agora também confere tentativas, pré-teste, tópicos, cards do caderno e o registro de workspaces com seus bancos) já rodam nos jobs existentes:

| Job | Cobre |
| --- | --- |
| `linux` | Spotless, detekt, `allTests`, `koverVerify`, build do desktop e o `reopen.ts` |
| `windows` | testes de desktop e build do desktop |
| `android` | testes de host, APK de debug e a compilação dos testes instrumentados |

O teste de criação de workspace (`WorkspaceFilesTest`) mexe em arquivos de verdade e roda nos três jobs; o Windows é o primeiro lugar onde o `deleteRecursively` e os caminhos serão exercitados nesse sistema, então a primeira execução pede atenção. Primeira execução com as áreas novas (push `51b4d62`): `CI (kmp)` verde nos jobs Linux, Android e Windows, e `CI` do Electron verde, sem ajustes.
