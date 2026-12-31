# Desenho: outros formatos de livro no Acervo

## 1.6 Rough mockups

[`mockups/acervo-formats.html`](mockups/acervo-formats.html), aprovado pelo dono em 2026-12-31: cartões com selos de
formato (o destacado é o que abre), menu "Abrir como", leitor no PC/tablet e no celular com o painel "Aa", e os
estados de livro que não abre. [mem: M-12, M-23]

## 2.1 Codebase analysis

- `core/acervo`: a varredura (`AcervoScan`) só transforma PDF em livro; `BookFiles.list` só conta os demais.
- `acervo.db` (migrações 0000 a 0004): `book` e `book_file` têm **um** arquivo por livro; `book_state` guarda página;
  `book_read` a marca de lido; `book_copy` quem tem o arquivo. Sincronização no protocolo 10, que exige versão igual.
- O leitor é um só: `ReaderSource` (tela) sobre `PdfReading` e a porta `PdfDocuments` (PDFBox no computador, PDFium
  no Android). Um motor que entregue páginas entra por essa porta.
- `FolderBookFiles.keep` dá sempre a extensão `.pdf` ao arquivo que chega; `fileTitle` só tira `.pdf`.

### Prova de viabilidade (2026-12-31, computador, livros fictícios)

Feita com o pacote Python oficial do MuPDF (motor 1.28). **A ligação Java e o Android não foram testados.**

| Item | Resultado |
|---|---|
| EPUB de 3.595 páginas | diagramação em menos de 1 s, busca inteira em 1,5 s, pico de 250 MB no processo de teste |
| Script e imagem remota no EPUB | não executado; nenhuma requisição |
| Marcador do motor (`makeBookmark`) | só vale no documento aberto: **não serve** para guardar |
| Posição "capítulo + nº de caracteres sem espaço nem hífen" | mesmo trecho com outra letra e outra tela |
| MOBI (gerado pelo Calibre) | abre; um capítulo só e **sem sumário** |
| AZW3 | **não abre** (sai em branco) |

## 2.6 Domain design

```mermaid
flowchart LR
  folder["Pasta de livros (só leitura)"] --> scan["AcervoScan<br/>agrupa formatos"]
  scan --> db[("acervo.db<br/>book, book_format,<br/>book_position")]
  db <--> sync["Sincronização<br/>protocolo 11"]
  ui["Acervo e leitor"] --> svc["AcervoService / BookReader"]
  svc --> db
  svc --> pdf["PdfDocuments<br/>PDFBox / PDFium"]
  svc --> reflow["ReflowDocuments<br/>MuPDF"]
```

O PDF continua no motor de hoje; o MuPDF atende só os formatos de texto fluido.

### Dados (migração `acervo/0005`)

```mermaid
erDiagram
  book ||--o{ book_format : "tem"
  book ||--o{ book_position : "posição por formato"
  book ||--o| book_read : "lido"
  book_format ||--o| book_file : "arquivo neste aparelho"
  book_format ||--o{ book_copy : "quem tem"
```

| Tabela | Sincroniza | Conteúdo |
|---|---|---|
| `book_format` (nova) | sim | `uid = livro:formato`, tamanho, hash do conteúdo, nome do arquivo, `deleted_at` |
| `book_position` (nova) | sim | `uid = livro:formato`, capítulo, deslocamento em caracteres, fração lida (para o "%") |
| `book_file` | não | passa a ter chave `(livro, formato)` |
| `book_wish` | não | ganha o formato pedido |
| `book_copy` | sim | ganha o formato; as linhas de hoje valem como `pdf` |
| `book`, `book_state`, `book_read`, `book_ink` | sim | sem mudança; `book.format` é o formato que abre por padrão |

A migração cria um `book_format` `pdf` para cada livro atual, com o mesmo `uid` de livro: progresso, desenhos, marca,
nome e ocultação ficam como estão (FR-3). Antes dela, cópia do `acervo.db` como já é feito (NFR-6). A posição em PDF
continua em `book_state.page`.

### Agrupamento (FR-2)

Pasta com `metadata.opf`: um livro. Sem ele: mesma pasta e mesmo nome sem extensão. Um segundo arquivo do mesmo
formato na mesma pasta vira livro à parte, como hoje. Um formato novo numa pasta já catalogada entra no livro
existente. A proteção contra pasta não montada passa a olhar todos os formatos, não só PDF.

### ADRs

- **ADR-1, motor MuPDF** (FR-8 a FR-15; decisão do dono). Gera páginas, reaproveita o leitor, lê EPUB e MOBI, não
  executa script. Descartados: layout próprio com jsoup (cerca de três vezes o trabalho, só EPUB) e WebView (navegador
  embutido de mais de 100 MB no computador, scripts a bloquear). Consequências: biblioteca nativa; AZW3 não abre
  (FR-16, revisa a FR-15 para "MOBI"); MOBI pode não ter sumário (exceção à FR-9).
- **ADR-2, natives do computador compilados do código oficial** (decisão do dono). Tag fixa, a mesma versão do
  `com.artifex.mupdf:fitz` do Android, para Linux e Windows, no CI, com o resultado em cache. Descartado o pacote de
  terceiro `mupdf4j`. Fontes CJK podem ficar de fora do build para reduzir tamanho.
- **ADR-3, posição própria** (FR-12, FR-18): `(capítulo, caracteres sem espaço e sem hífen antes do topo da página)`.
  O marcador do motor não persiste e a página muda com a tela.
- **ADR-4, um cartão com tabela de formatos** em vez de um livro por arquivo agrupado só na tela (FR-2, FR-3, FR-17):
  cópia, hash e posição são por arquivo.
- **ADR-5, um único salto de protocolo**: as duas tabelas novas entram juntas na UNIT-1, mesmo que a posição só seja
  usada na UNIT-3.
- **ADR-6, aberto para o futuro** (BL-123, BL-124, BL-126): a porta nova entrega caracteres por página como a do PDF,
  e a âncora de um destaque usará o mesmo deslocamento da ADR-3. Nada disso é construído agora.

### Tamanho e segurança

- Natives medidos em pacotes prontos: cerca de 32 MB comprimidos por sistema no computador (hoje: MSI 120 MB, deb
  106 MB); Android 5 a 6 MB por ABI, cerca de 21 MB com as quatro (APK hoje 83 MB). Medir de novo com o build próprio.
- Antes de abrir um zip (EPUB): limite de tamanho descompactado e de entradas; recursos só de dentro do arquivo.
- DRM: `META-INF/encryption.xml` (que não seja só fonte) ou o campo de cifra do cabeçalho MOBI; o cartão diz
  "Protegido (DRM)".
- Uma falha nativa do motor derruba o processo. Antes de abrir, o aparelho anota o livro; se a anotação ficar, o
  cartão diz "Não foi possível abrir" e não tenta de novo sozinho.
- Um documento por vez em cada thread do motor (trava por documento); poucas páginas em cache, como no PDF.

## 2.8 Contracts

```kotlin
/** Page layout of a flowing book: the screen in points and the size of the letter. */
data class ReflowSpec(val width: Double, val height: Double, val em: Double, val colors: PageColors)

/** A place in the text that does not depend on the layout. */
data class TextPosition(val chapter: Int, val offset: Int)

/** Flowing books drawn as pages; everything else is the reading of a PDF. */
interface ReflowDocuments : PdfDocuments {
    suspend fun layout(path: String, spec: ReflowSpec)
    suspend fun positionOf(path: String, page: Int): TextPosition
    suspend fun pageOf(path: String, position: TextPosition): Int
}
```

- A tela pede a diagramação quando muda o tamanho, a letra ou o tema, e volta à página de `pageOf` da posição atual.
- Letra e tema são preferências do aparelho; o formato escolhido em "Abrir como" também.
- No EPUB/MOBI o leitor esconde seleção, caneta e criação de itens. Os links de página (menções e MCP) valem só para
  livros cujo formato padrão é PDF.

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1<br/>Todos os livros na lista"] --> U3
  U2["UNIT-2<br/>Motor MuPDF"] --> U3["UNIT-3<br/>Ler EPUB no PC"]
  U3 --> U4["UNIT-4<br/>Tablet, celular e cópia"]
  U4 --> U5["UNIT-5<br/>MOBI"]
```

| Unit | O que entrega | Requisitos | Pronto quando |
|---|---|---|---|
| UNIT-1 | Varredura de todos os formatos, um cartão por livro, capa e título pelo `metadata.opf`/`cover.jpg`, estados, migração 0005 e protocolo 11. PDF segue como hoje; os outros ainda não abrem | FR-1 a FR-4, FR-6, FR-7 (Calibre), FR-16, FR-18 (formatos), NFR-4, NFR-6, NFR-7 | Os livros aparecem; progresso antigo intacto; dois aparelhos sincronizam |
| UNIT-2 | MuPDF no Android e nos natives do computador pelo CI, porta `ReflowDocuments`, licença e tamanhos | NFR-1 a NFR-3, NFR-5 | Abre EPUB fictício no Linux, no Windows (CI) e num emulador; posição e metas provadas pela ligação Java. Se falhar, volta ao dono |
| UNIT-3 | Ler EPUB no computador: páginas e contínuo, "Aa" (letra e tema), sumário, busca, continuar, %, marca de lido, "Abrir como" | FR-5, FR-7 (do arquivo), FR-8 a FR-14, FR-18 (posição) | Fluxo completo nos testes de tela e no app |
| UNIT-4 | Leitor em tablet e celular; cópia por formato entre aparelhos | FR-8, FR-11, FR-17 | Baixar e ler no emulador de telefone e de tablet |
| UNIT-5 | MOBI (sem sumário quando o arquivo não dá) e mensagem para AZW3 | FR-15, FR-16 | MOBI fictício lido nos três aparelhos |

### Assumptions & open questions

- A-5: a ligação Java se comporta como a de Python na prova (UNIT-2 confirma).
- A-6: cor de texto e fundo por tema saem pelo CSS do motor; a UNIT-2 confirma.
- A-7: compilar o MuPDF no Windows do CI é viável; é o maior risco da UNIT-2.
