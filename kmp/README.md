# MIND multiplataforma (`kmp/`)

App novo do MIND em Kotlin Multiplatform (Compose Multiplatform), para Linux, Windows e Android.
Convive com o app em Electron da raiz do repositório até a paridade (ver `.aidlc/roadmap.md`).

## Módulos

| Módulo       | Papel                                                                       |
| ------------ | --------------------------------------------------------------------------- |
| `core`       | Código comum: contrato, regras e portas. Sem SQLite, Compose nem plataforma |
| `data`       | Adaptadores de banco (SQLDelight e SQLite empacotado)                       |
| `ui`         | Telas Compose compartilhadas                                                |
| `desktopApp` | Janela desktop (Linux e Windows)                                            |
| `androidApp` | App Android                                                                 |

## Requisitos

- JDK para rodar o Gradle (o JDK 21 do projeto é baixado pelo Gradle sozinho).
- Android SDK com a plataforma 37.0 (`sdkmanager "platforms;android-37.0"`); aponte `sdk.dir` em
  `kmp/local.properties` (arquivo ignorado pelo git) ou defina `ANDROID_HOME`.

## Comandos

Da raiz do repositório, pelo `Makefile` (`make help` lista todos):

| Comando             | O que faz                                                                             |
| ------------------- | ------------------------------------------------------------------------------------- |
| `make kmp-run`      | abre a janela desktop                                                                 |
| `make kmp-android`  | instala no emulador ou no aparelho ligado (`adb devices`) e abre o app                |
| `make kmp-fmt`      | formata os arquivos Kotlin                                                            |
| `make kmp-check`    | Spotless, detekt, testes, cobertura e o build de debug do Android                     |
| `make kmp-licenses` | relatório de licenças em `desktopApp/build/reports/licenses/`                         |
| `make kmp-clean`    | remove a saída do build                                                               |
| `make check-all`    | a verificação completa da intent: Electron (`make check`) e `kmp/` (`make kmp-check`) |

Os alvos chamam o `./gradlew` dentro de `kmp/`; dá para rodar o Gradle direto de lá se preferir.
`make kmp-android` usa o `adb` do PATH (ou `make kmp-android ADB=~/Android/Sdk/platform-tools/adb`).

## Pasta de dados e segurança

O app novo **só grava numa pasta marcada como cópia** (arquivo `.mind-kmp-data`). Uma pasta sem a marca abre
somente leitura, e a marca só é criada depois que você confirma na tela. No desktop o padrão é
`~/.config/mind-kmp` (a pasta do app em Electron, `~/.config/mind`, é tratada como protegida); no Android é
`files/mind`. Copie a pasta de dados do Electron para lá antes de abrir. O app não tem permissão de rede.

## Telas (R4, 1ª metade)

Hoje, Estudar (teclado no desktop: espaço mostra a resposta, 1 a 4 avaliam), Praticar (A a D, Enter e setas no
desktop), Caderno, Tempo e Estatísticas (com os tópicos e o pré-teste de cada material), mais a gestão de
workspaces (criar, renomear e excluir digitando o nome). Menu lateral a partir de 840 dp e barra inferior abaixo
disso. As dicas de teclado só aparecem no desktop; no tablet todo botão existe.

## Paridade com o app em Electron

As fixtures de `fixtures/parity/` são gravadas pelo código TypeScript e repetidas pelo Kotlin nos testes
(`StudyScenarioTest`, `TimeScenarioTest`). Os bancos que o Kotlin grava nos testes (`kmp/build/reopen`) precisam
abrir no núcleo do Electron:

```sh
make kmp-check && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

A CI (`.github/workflows/kmp-ci.yml`) faz os dois passos no job do Linux.

## Regras

- Código, comentários e commits em inglês; textos ao usuário em pt-BR.
- Todo arquivo `.kt` e `.kts` começa com o cabeçalho `Filename`, `Created on` e `Author`
  (verificado por `scripts/check-headers.mjs`).
- Cobertura mínima de 80% de linhas no `core` (Kover).
- Dependências novas precisam de licença compatível com AGPL-3.0.
