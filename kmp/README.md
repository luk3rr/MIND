# MIND multiplataforma (`kmp/`)

App novo do MIND em Kotlin Multiplatform (Compose Multiplatform), para Linux, Windows e Android.
Convive com o app em Electron da raiz do repositório até a paridade (ver `.aidlc/roadmap.md`).

## Módulos

| Módulo       | Papel                                                                       |
| ------------ | --------------------------------------------------------------------------- |
| `core`       | Código comum: contrato, regras e portas. Sem SQLite, Compose nem plataforma |
| `data`       | Adaptadores de banco (SQLDelight, a partir do UNIT-3)                       |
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

## Regras

- Código, comentários e commits em inglês; textos ao usuário em pt-BR.
- Todo arquivo `.kt` e `.kts` começa com o cabeçalho `Filename`, `Created on` e `Author`
  (verificado por `scripts/check-headers.mjs`).
- Cobertura mínima de 80% de linhas no `core` (Kover).
- Dependências novas precisam de licença compatível com AGPL-3.0.
