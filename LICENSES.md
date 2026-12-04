# Licenças das dependências

Verificado em 2026-11-28 (UNIT-1) com `./gradlew :desktopApp:generateLicenseReport`, sobre o
`runtimeClasspath` do `desktopApp`.

| Licença                                             | Dependências |
| --------------------------------------------------- | ------------ |
| Apache License 2.0 (com três grafias nos metadados) | 98 de 98     |

Apache-2.0 é compatível com a AGPL-3.0-or-later do projeto [mem: M-37]. Os plugins de build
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

## Acrescentada no UNIT-4 (2026-11-28)

| Origem                                                          | Licença                                      |
| --------------------------------------------------------------- | -------------------------------------------- |
| Porte do `ts-fsrs` 6.0.0 para Kotlin (código no próprio `core`) | MIT, com o [aviso abaixo](#avisos-de-terceiros) |

A `FsrsKt` (GPL-3.0) foi avaliada e **não** foi adotada: a GPL-3.0 pode ser combinada com a AGPL-3.0 (§ 13 da
GPLv3), mas o código dela não tem etapas de aprendizado e não reproduz o agendamento do `ts-fsrs`.

## Acrescentada na sincronização por rede local (2026-11-29)

| Dependência                                                               | Licença                                                       |
| ------------------------------------------------------------------------- | ------------------------------------------------------------- |
| Bouncy Castle (`bcpkix-jdk18on`, `bcprov-jdk18on`, `bcutil-jdk18on`) 1.87 | Bouncy Castle License (estilo MIT), compatível com a AGPL-3.0 |

Usada só para criar o certificado auto-assinado de cada dispositivo. O canal TLS usa o JSSE do JDK e do
Android, sem Ktor (o servidor CIO do Ktor não aceita certificado de cliente).

| JmDNS 3.6.5 (só no desktop, descoberta por multicast DNS) | Apache-2.0 |

## Acrescentada na importação de documentos (2026-12-02)

| Dependência                                                                               | Licença                               |
| ----------------------------------------------------------------------------------------- | ------------------------------------- |
| Apache PDFBox 3.0.8 (`pdfbox`, `pdfbox-io`, `fontbox`; só no desktop) e `commons-logging` | Apache-2.0, compatível com a AGPL-3.0 |

Lê o texto dos PDFs (decisão M-26). O Word é lido pelo próprio app, sem biblioteca.

| Dependência                                                            | Licença          |
| ---------------------------------------------------------------------- | ---------------- |
| Readability4J 1.0.8 e jsoup 1.21.2 (texto principal de páginas da web) | Apache-2.0 e MIT |
| SLF4J API (trazida pelo Readability4J)                                 | MIT              |

## Acrescentada no OCR (2026-12-02)

| Dependência                                                                                           | Licença                                    |
| ----------------------------------------------------------------------------------------------------- | ------------------------------------------ |
| Tesseract 5.5.3 e Leptonica 1.87.0 (bibliotecas nativas, só no desktop)                               | Apache-2.0 e BSD de 2 cláusulas            |
| JavaCPP e presets 1.5.14                                                                              | Apache-2.0 (escolhida entre as oferecidas) |
| Dados de língua `por` e `eng` (4.0.0_best_int), copiados em `data/src/desktopMain/resources/tessdata` | Apache-2.0                                 |

## Avisos de terceiros

### ts-fsrs 6.0.0 (porte para Kotlin em `core/.../fsrs/`)

O agendador FSRS-6 (`Fsrs6.kt`, `FsrsEngine.kt`, `FsrsCardJson.kt`) é um **porte** do `ts-fsrs` 6.0.0 para
Kotlin. As fórmulas, o arredondamento e as etapas de aprendizado seguem o original. Projeto original:
<https://github.com/open-spaced-repetition/ts-fsrs>.

```text
MIT License

Copyright (c) 2026 Open Spaced Repetition

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

### Bouncy Castle 1.87

Copyright (c) 2000 - 2026 The Legion of the Bouncy Castle Inc. (https://www.bouncycastle.org).
Licença no estilo MIT: https://www.bouncycastle.org/licence.html. Usada para criar o certificado auto-assinado
de cada dispositivo na sincronização por rede local.
