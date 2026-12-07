# Design — acervo-refinements

## Dados

Migração `data/migrations/acervo/0001_book_extras.sql`, só `ALTER TABLE book ADD COLUMN`:

| Coluna | Tipo | Sentido |
|---|---|---|
| `custom_title` | text, nulo | nome dado pela pessoa; nulo = usa `title` (o vindo das fontes) |
| `hidden` | integer, 0 | 1 = oculto |
| `author` | text, nulo | autor das fontes; nulo = ainda não lido, vazio = lido e sem autor |

Os gatilhos `book_au` já registram a mudança em `change`. `title` continua sendo o nome das fontes, sempre reescrito
pela varredura; o nome mostrado é `custom_title ?: title` (D-2).

## Núcleo

- `AcervoWriter`: `renameBook(uid, customTitle?)`, `hideBook(uid, hidden)`, `saveAuthor(uid, author)`.
- `BookFiles.calibreAuthor`, `PdfDocuments.author` (PDFBox `documentInformation.author`); `authorOf(calibre, pdf)`.
- `AcervoService`: `rename(uid, title?)` (nulo ou vazio volta ao original, só via "Voltar ao nome original"),
  `setHidden(uid, hidden)`; ler livro novo também lê o autor; livro `ok` com `author` nulo é lido de leve (só autor).
- `BookView`: `author`, `hidden`, `renamed`; `title` já é o nome mostrado. `TitleSource.CUSTOM` nos detalhes.

## Tela

- `BookFilter` (Visíveis, Ocultos, Todos) como `SelectBox` "Mostrar", preferência `acervo.show`.
- `visibleBooks` busca em "título autor" e filtra por `hidden`.
- Grade com `LazyGridState`; `GridScrollbar` (expect/actual: `VerticalScrollbar` no desktop, nada no Android) e botão
  "Voltar ao topo" flutuante quando `firstVisibleItemIndex > 0`.
- Menu do cartão: Renomear…, Voltar ao nome original, Ocultar da biblioteca / Mostrar na biblioteca.
