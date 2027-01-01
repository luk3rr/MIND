# Licenças das dependências

O MIND é distribuído sob a AGPL-3.0-or-later ([LICENSE](LICENSE)). Os componentes de terceiros mantêm as próprias
licenças. Os instaladores levam este arquivo, o `LICENSE`, o `NOTICE` e os textos de [`licenses/`](licenses) na pasta
`resources/legal` do app instalado (no Linux, `/opt/mind/lib/app/resources/legal`).

Verificado em 2026-12-05 com `make licenses` sobre o `runtimeClasspath` do `desktopApp` (194 artefatos) e abrindo o
`.deb` gerado. Os plugins de build (Spotless, detekt, Kover, relatório de licenças) não entram no aplicativo. O app
Android é publicado nas releases (`MIND.apk`) e ainda não tem relatório próprio; o que só ele leva para ler PDF está em
[Só no Android](#só-no-android).

## Bibliotecas (JVM)

| Componentes                                                                                                         | Licença                                        |
| ------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------- |
| Kotlin, kotlinx (coroutines, serialization, datetime, io, atomicfu), Compose Multiplatform, AndroidX, JetBrains JBR API | Apache-2.0                                 |
| SQLDelight, AndroidX SQLite (o SQLite empacotado é de domínio público)                                              | Apache-2.0                                     |
| Ktor, Coil, Okio (trazidos pelo desenho de Markdown)                                                                | Apache-2.0                                     |
| Apache PDFBox 3.0.8 (`pdfbox`, `pdfbox-io`, `fontbox`) e `commons-logging`; os `NOTICE` deles vão nos próprios jars | Apache-2.0                                     |
| Readability4J 1.0.8, JmDNS 3.6.5, ZXing 3.5.4, Skiko, JSpecify, JetBrains annotations                               | Apache-2.0                                     |
| JavaCPP e os presets de Tesseract e Leptonica 1.5.14                                                                | Apache-2.0 (escolhida entre as oferecidas)     |
| `markdown-renderer`, `latex`, `diagram` e `codehighlight` (`io.github.huarangmeng`)                                 | [MIT](#mit)                                    |
| jsoup 1.21.2 e SLF4J API                                                                                            | [MIT](#mit)                                    |
| Bouncy Castle 1.87 (`bcpkix`, `bcprov`, `bcutil`), só para o certificado de cada dispositivo na sincronização       | [Bouncy Castle](#bouncy-castle-187) (como MIT) |

## Código nativo, fontes, dados e runtime

| Componente                                                                                  | Licença                                                              |
| ------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| Runtime Java (OpenJDK), com os avisos dele em `lib/runtime/legal`                           | GPL-2.0 com a Classpath Exception                                    |
| Skia (dentro do Skiko) e as bibliotecas que ele embute (<https://skia.org>)                 | [BSD de 3 cláusulas](#skia) e as licenças dos componentes embutidos  |
| Tesseract 5.5.3                                                                             | Apache-2.0                                                           |
| Leptonica 1.87.0                                                                            | [BSD de 2 cláusulas](#leptonica-1870)                                |
| Embutidas na Leptonica: libjpeg-turbo, libpng, libtiff, libwebp, OpenJPEG, zlib             | IJG e BSD de 3 cláusulas, libpng, libtiff, BSD, BSD de 2, zlib       |
| `libgomp` (GCC), distribuída junto da Leptonica                                             | GPL-3.0 com a [GCC Runtime Library Exception](https://www.gnu.org/licenses/gcc-exception-3.1.html) |
| Dados de língua `por` e `eng` do Tesseract (`4.0.0_best_int`)                               | Apache-2.0                                                           |
| Fontes KaTeX (dentro de `latex-fonts-katex`)                                                | [SIL OFL 1.1](licenses/OFL-1.1.txt)                                  |

## MuPDF (EPUB e MOBI, no computador e no Android)

O [MuPDF](https://mupdf.com) 1.28.5, da Artifex Software, é distribuído sob a **AGPL-3.0**, a mesma licença do MIND
([LICENSE](LICENSE)). No computador ele é compilado do código oficial, sem modificações, por
[`scripts/build-mupdf.sh`](scripts/build-mupdf.sh), que fixa o commit; no Android vem do artefato
`com.artifex.mupdf:fitz` de <https://maven.ghostscript.com>. Fonte correspondente:
<https://github.com/ArtifexSoftware/mupdf> na tag `1.28.5`.

| Embutido na biblioteca do MuPDF                                   | Licença                                      |
| ----------------------------------------------------------------- | -------------------------------------------- |
| jbig2dec e extract (Artifex)                                      | AGPL-3.0                                     |
| FreeType                                                          | FreeType License                             |
| HarfBuzz                                                          | MIT ("Old MIT")                              |
| libjpeg                                                           | IJG                                          |
| OpenJPEG e cmark-gfm                                              | BSD de 2 cláusulas (cmark-gfm tem partes MIT) |
| Little CMS (versão da Artifex) e Brotli                           | MIT                                          |
| Gumbo                                                             | Apache-2.0                                   |
| zlib                                                              | zlib                                         |
| Fontes URW (as 14 do PDF), Noto e Charis SIL                      | [SIL OFL 1.1](licenses/OFL-1.1.txt)          |

## Só no Android

| Componente                                                                                  | Licença                                                              |
| ------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| PdfiumAndroidKt 2.0.3 (`io.legere:pdfiumandroid`)                                           | Apache-2.0                                                           |
| PDFium (<https://pdfium.googlesource.com/pdfium>), biblioteca nativa levada pelo binding    | Apache-2.0 e BSD de 3 cláusulas                                      |
| Embutidas no PDFium: FreeType, libjpeg-turbo, libpng, OpenJPEG, Little CMS, zlib            | FreeType License, IJG e BSD, libpng, BSD de 2, MIT, zlib             |

Portions of this software are copyright © The FreeType Project (<https://freetype.org>). All rights reserved.

This software is based in part on the work of the Independent JPEG Group.

O texto da Apache-2.0 está em [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt). A Apache-2.0, a MIT, as BSD, a
OFL (para fontes) e a GPL com exceções acima são compatíveis com a distribuição junto da AGPL-3.0-or-later.

## Avisos de terceiros

### ts-fsrs 6.0.0 (porte para Kotlin em `core/.../fsrs/`)

O agendador FSRS-6 (`Fsrs6.kt`, `FsrsEngine.kt`, `FsrsCardJson.kt`) é um **porte** do `ts-fsrs` 6.0.0 para
Kotlin. As fórmulas, o arredondamento e as etapas de aprendizado seguem o original. Projeto original:
<https://github.com/open-spaced-repetition/ts-fsrs>. Licença [MIT](#mit).

### MIT

```text
MIT License

Copyright (c) 2026 Open Spaced Repetition (ts-fsrs)
Copyright (c) 2026 huarangmeng (markdown-renderer, latex, diagram, codehighlight)
Copyright (c) 2009-2025 Jonathan Hedley (jsoup)
Copyright (c) 2004-2023 QOS.ch (SLF4J)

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

### Leptonica 1.87.0

```text
Copyright (C) 2001-2020 Leptonica.  All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the
following conditions are met:
1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following
   disclaimer.
2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the
   following disclaimer in the documentation and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS ``AS IS'' AND ANY EXPRESS OR IMPLIED WARRANTIES,
INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED.  IN NO EVENT SHALL ANY CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY,
OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT,
STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE,
EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

### Skia

```text
Copyright (c) 2011 Google Inc. All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the
following conditions are met:
  * Redistributions of source code must retain the above copyright notice, this list of conditions and the following
    disclaimer.
  * Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the
    following disclaimer in the documentation and/or other materials provided with the distribution.
  * Neither the name of the copyright holder nor the names of its contributors may be used to endorse or promote
    products derived from this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

### Fontes KaTeX

Copyright (c) 2009-2010 Design Science, Inc. Copyright (c) 2014-2018 Khan Academy. Com os nomes de fonte reservados
`KaTeX_*`. Licenciadas sob a [SIL Open Font License 1.1](licenses/OFL-1.1.txt).

### Bouncy Castle 1.87

Copyright (c) 2000 - 2026 The Legion of the Bouncy Castle Inc. (https://www.bouncycastle.org).
Licença no estilo MIT: https://www.bouncycastle.org/licence.html. Usada para criar o certificado auto-assinado
de cada dispositivo na sincronização por rede local.

```text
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
