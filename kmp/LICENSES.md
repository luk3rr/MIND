# Licenças das dependências do `kmp/`

Verificado em 2026-11-28 (UNIT-1) com `./gradlew :desktopApp:generateLicenseReport`, sobre o
`runtimeClasspath` do `desktopApp`.

| Licença                                             | Dependências |
| --------------------------------------------------- | ------------ |
| Apache License 2.0 (com três grafias nos metadados) | 98 de 98     |

Apache-2.0 é compatível com a AGPL-3.0-or-later do projeto [mem: M-6]. Os plugins de build
(Spotless, detekt, Kover, relatório de licenças) não entram no aplicativo distribuído.

O app Android usa as bibliotecas AndroidX e do Compose, também Apache-2.0. O relatório dele ainda não
é gerado (o plugin cobre o `desktopApp`); repetir a verificação quando uma biblioteca nova entrar,
em especial no UNIT-4 (FSRS) e no UNIT-5 (LaTeX), que têm licença a conferir.

## Acrescentadas no UNIT-3 (2026-11-28)

| Dependência                                   | Licença                                              |
| --------------------------------------------- | ---------------------------------------------------- |
| SQLDelight (`runtime` e o plugin Gradle)      | Apache-2.0                                           |
| `androidx.sqlite` e `sqlite-bundled` (Google) | Apache-2.0; o SQLite empacotado é de domínio público |
| `kotlinx-coroutines` (testes)                 | Apache-2.0                                           |

O relatório gerado do `desktopApp` ainda não inclui o módulo `data`; ele entra quando o app desktop passar a
depender dele (UNIT-6).
