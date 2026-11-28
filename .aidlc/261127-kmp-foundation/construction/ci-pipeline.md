# CI — kmp-foundation

Arquivo: `.github/workflows/kmp-ci.yml` (separado do `ci.yml` do Electron, que ficou idêntico). Validado localmente com `actionlint` 1.7.12; **ainda não foi executado no GitHub** (precisa de `git push`).

## Gatilhos

`push` na `main` e `pull_request`, só quando mudam `kmp/**`, `fixtures/parity/**`, `scripts/make-parity-fixtures.ts`, `scripts/parity/**` ou o próprio workflow. Execuções antigas da mesma referência são canceladas.

## Jobs e portões

| Job | Roda em | Portões |
|---|---|---|
| `linux` | ubuntu-latest | Spotless, detekt, `allTests`, `koverVerify` (80% de linhas no `core`), `:desktopApp:build` |
| `windows` | windows-latest | testes do desktop dos três módulos, `:desktopApp:build` (sem instalador) |
| `android` | ubuntu-latest | testes de host do `core` e do `data`, `:androidApp:assembleDebug`, APK enviado como artefato por 7 dias |

## Cache e ambiente

JDK 21 (Temurin), `gradle/actions/setup-gradle@v4` (cache do Gradle), daemon desligado, permissões só de leitura. Cada job instala a plataforma `android-37.0` com o `sdkmanager` (no Windows, `sdkmanager.bat`).

## Fora da CI, de propósito

- Instaladores (.deb, Windows, APK assinado): R8.
- Testes instrumentados no emulador: rodam à mão com `make kmp-device-test`.
- Verificação do Electron: segue no `ci.yml`.

## Riscos

1. Primeira execução: o passo do `sdkmanager.bat` no Windows pode precisar de ajuste.
2. Uma mudança em `fixtures/parity` ou no gerador dispara só esta CI; o Vitest confere a frescura das fixtures no `ci.yml` do Electron.
