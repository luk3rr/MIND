# Avisos de terceiros (`kmp/`)

## ts-fsrs 6.0.0 (porte para Kotlin em `core/.../fsrs/`)

O agendador FSRS-6 do app em Kotlin (`Fsrs6.kt`, `FsrsEngine.kt`, `FsrsCardJson.kt`) é um **porte** do
`ts-fsrs` 6.0.0, que o núcleo TypeScript usa. As fórmulas, o arredondamento e as etapas de aprendizado
seguem o original, para o mesmo cartão receber o mesmo resultado nos dois apps. Projeto original:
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

## Bouncy Castle 1.87

Copyright (c) 2000 - 2026 The Legion of the Bouncy Castle Inc. (https://www.bouncycastle.org).
Licença no estilo MIT: https://www.bouncycastle.org/licence.html. Usada para criar o certificado auto-assinado
de cada dispositivo na sincronização por rede local.
