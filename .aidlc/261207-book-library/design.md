# Design — book-library

## 1.6 Rough mockups

`mockups/acervo.html` (oito abas, dois temas), aprovado no gate 1.6 em 2026-12-07.

## 2.1 Codebase analysis

Resumo em `requirements.md` §2.1; detalhes em `.aidlc/codekb/MIND/` (`data-model.md`), `docs/guides/style-guide.md` e na intent `261206-study-sets`.

## 2.5 Refined mockups

O mockup do 1.6 vale. O desenho acrescenta: a ordem do seletor vai para a preferência do aparelho; "Detalhes" mostra caminho relativo, tamanho, páginas, de onde vieram o título e a capa; o cartão "Atualizado" some quando o livro é aberto; o botão "Acervo" da tela Workspaces e a entrada do menu são o mesmo destino (M-22: tudo que tem tecla também tem botão; nenhuma tecla nova).

## 2.6 Domain & components

### Componentes

```mermaid
flowchart LR
  UI["ui: AcervoScreen, AcervoModel,\nBookCard, BookMenu, AcervoDialogs,\nReaderScreen (fonte do livro)"] --> API["core: AcervoApi"]
  UI --> RS["ReaderSource\n(material | livro)"]
  RS --> RAPI["core.reader (material)"]
  RS --> BAPI["core.acervo (livro)"]
  API --> SVC["AcervoService (varredura, regras)"]
  BAPI --> SVC
  SVC --> SES["AcervoSession (trava, banco, só leitura)"]
  SVC --> FILES["BookFiles (porta): listar, tamanho/data, hash,\nOPF, cover.jpg, cache de capas"]
  SVC --> PDF["PdfDocuments: tamanhos, título,\nindice, página 1, release"]
  SES --> ST["AcervoStore (porta)"]
  ST --> SQL["data: SqlAcervoStore -> acervo.db"]
  FILES --> DESK["desktopMain: java.io.File, SHA-256 em fluxo"]
  PDF --> PB["PdfBoxDocuments (abertura direta)"]
```

A varredura e as regras vivem em `core` e só falam com portas; o desktop dá as portas de arquivo e de PDF. A pasta do acervo não é do banco: o `AcervoApi` recebe `root` em cada chamada, e a tela a lê da preferência do aparelho (FR-2).

### Modelo de dados (`acervo.db`)

```mermaid
erDiagram
  book ||--o| book_state : "book_uid"
  book ||--o| book_file : "book_uid"
  book { text uid text rel_path text format text title text content_hash text created_at text deleted_at }
  book_state { text book_uid text page text zoom text continuous text opened_at }
  book_file { text book_uid text size text modified_at text status text cover text title_source text seen_at }
```

- `book(uid, rel_path, format, title, content_hash, created_at, deleted_at)`: **viaja**. `rel_path` relativo à pasta, com `/`. `content_hash` é o último SHA-256 conhecido (nulo até abrir). `title` é o nome mostrado, já resolvido (Calibre > PDF > arquivo). Sem índice único no caminho (um aparelho pode ter outro caminho depois).
- `book_state(book_uid, page, zoom, continuous, opened_at)`: **viaja** (maior `stamp` vence, como o vínculo das coleções). `zoom` nulo = ajustar à largura. `opened_at` ordena "Aberto por último".
- `book_file(book_uid, size, modified_ms, status, cover_name, title_source, seen_at)`: **local** (nada disso vale em outro aparelho). `status`: `ok`, `missing`, `locked`, `broken`. `cover_name` é o nome do arquivo no cache; `title_source` diz de onde veio o título (`calibre`, `pdf`, `file`).
- `change(entity, uid, seq, stamp, device)`, `writer(device, now_ms, last_stamp, last_seq)` e gatilhos `*_ai`, `*_au`, `*_bd` (recusa `DELETE`) só em `book` e `book_state`, idênticos aos de `collections.db`. `book_file` não tem gatilho de mudança: é local.
- Teste de classificação: toda coluna de toda tabela está listada como "viaja" ou "local" num único lugar.
- Cache de capas: `<dados>/cache/acervo/<uid>-<size>-<mtime>.png`; apagável a qualquer hora.

### Regras de domínio (core)

**Estado de um livro** (por varredura, com a pasta acessível):

```mermaid
stateDiagram-v2
  [*] --> ok : novo PDF legível
  [*] --> locked : PDF com senha
  [*] --> broken : PDF corrompido
  ok --> ok : mesmo tamanho e data
  ok --> ok : editado (relê hash, capa, título, índice; mantém uid e progresso)
  ok --> missing : arquivo sumiu
  missing --> ok : voltou no caminho ou em outro (mesmo conteúdo)
  ok --> [*] : Remover do catálogo (marca deleted_at)
  missing --> [*] : Remover do catálogo
```

**Algoritmo do reescaneamento** (`AcervoService.scan(root)`), sem escrever na pasta e sem ler arquivo que não mudou:

1. Se `root` não existe ou não é legível: devolve "pasta fora do ar" e não altera nada (FR-10).
2. Lista os arquivos (recursivo, sem pastas ocultas, sem seguir symlink de pasta): para cada PDF anota `rel_path`, tamanho e data; para cada outro arquivo de livro conhecido (epub, mobi, azw3, djvu, cbz...) só conta a extensão.
3. Casa por caminho com os livros vivos: **igual** (tamanho e data iguais) → nada; **diferente** → "editado": apaga o hash, marca para refazer capa, título e índice; mantém uid e estado (FR-7); caminho **novo** → candidato a livro novo.
4. Os livros cujo caminho não apareceu são candidatos a "sumido". Para cada candidato a novo, procura um sumido de mesmo tamanho; se o sumido tem hash, calcula o hash do novo (só dos candidatos) e, se for igual, é **movido** (atualiza `rel_path`, mantém tudo); se o sumido não tem hash, mesmo tamanho e mesma data de modificação bastam (FR-8). O que sobra de novo vira livro novo; o que sobra de sumido vira `missing` (FR-9).
5. Um `missing` cujo caminho volta (ou que um candidato novo reconhece) volta a `ok`.
6. Trabalho pesado (hash, capa, título, índice) é enfileirado e feito um de cada vez fora da tela; cancelar para entre dois livros; tudo o que já foi gravado está consistente (cada livro em uma transação).

**Abrir um livro** (`AcervoApi.open(root, uid)`): resolve `root + rel_path`; se o arquivo não existe, devolve "Arquivo não encontrado"; calcula o hash em fluxo se `content_hash` é nulo e o grava; devolve o caminho e o estado guardado. Uma mudança de tamanho/data entre a varredura e a abertura é tratada como "editado" na hora (mesma rotina do passo 3).

**Nome e capa**: `titleOf(opf, pdfTitle, fileName)` e `coverOf(coverJpg, page1)` são funções puras sobre o que as portas devolvem; título em branco não conta.

**Leitura**: a página lembrada é limitada ao total (`coerceIn`), como no leitor de materiais; o zoom é limitado a `MIN_ZOOM..MAX_ZOOM`.

### O leitor de livros

```mermaid
sequenceDiagram
  participant T as AcervoScreen
  participant M as ReaderModel
  participant S as BookSource
  participant A as AcervoApi
  participant P as PdfBoxDocuments
  T->>M: abrir(livro)
  M->>S: info()
  S->>A: open(root, uid)  (hash se faltar)
  A-->>S: caminho + página, zoom, modo guardados
  S->>P: pageSizes(path)  (abertura direta do arquivo)
  P-->>M: páginas
  M->>S: page(n), layout(n), search, outline
  M->>S: savePosition(page, zoom, continuous)
  S->>A: saveState(uid, ...)  (só se pode gravar)
```

`ReaderModel` ganha a interface `ReaderSource` (info, outline, page, layout, search, locate, savePosition e as capacidades `canGenerate`, `tracksTime`); `MaterialSource(core, workspaceId, materialId)` mantém o comportamento de hoje sem mudança visível, `BookSource(core.acervo, root, uid)` serve o livro. O construtor atual do `ReaderModel` continua valendo e monta o `MaterialSource`. Sem `canGenerate`, a barra de seleção só mostra "Copiar" e o `NovoItemModel` não é pedido. O modo de rolagem do livro é do livro (um `ReadingMode` por livro, que grava em `book_state`); o global dos materiais não se mexe. O zoom inicial do livro vem do estado guardado e cada mudança de zoom o regrava (com a mesma espera de 800 ms da página).

### Abertura direta do PDF (NFR-1)

`PdfBoxDocuments.load(path)` passa a `Loader.loadPDF(File(path))` (PDFBox lê o arquivo sob demanda, com leitor de acesso aleatório). A chave dos documentos abertos passa a ser `caminho|tamanho|data`, para recarregar um arquivo editado; ganha `release(path)` para fechar os documentos de um caminho quando o leitor fecha (no Windows o arquivo aberto trava a edição), e `title(path)` (metadados `Info.Title`). A rotina de importação continua lendo bytes (fora de escopo). Capas e a página 1 usam `draw(path, 1, escala)`; o tamanho de capa é pequeno (largura máxima 360 px) para o PDF escaneado grande não custar memória.

### Telas e navegação

- `AppModel.acervoOpen` (como `syncOpen`) abre a tela por cima da lista de Workspaces; dentro do workspace `Section.ACERVO` é a entrada do menu (`MenuEntry.ACERVO`, depois de Biblioteca), e o `ShellModels` só a mostra onde `core.acervo.available`.
- `AcervoModel` (varredura em curso, filtro, ordem, estados dos cartões) mora em `AppModel` para sobreviver à troca de tela; a pasta e a ordem ficam em `SessionMemory.preference("acervo-folder")`/`("acervo-order")`.
- Cartões em grade (`Card` de `ui/controls`), `OutlinedTextField` de busca (mesmo `findByName`), `Select` da ordem, `ActionMenu` do cartão, diálogos de confirmação como os de coleção. O seletor de pasta é `JFileChooser` em modo de pastas (o `FileDialog` do AWT não escolhe pasta no Linux), com o campo de caminho como alternativa.
- A leitura do livro usa `ReaderScreen` com `onBack` para o Acervo e `LocalPdfWindow`/`ReaderWindows` para a janela (uma por livro; chave do livro no lugar do material).

### Riscos

| Risco | Resposta |
|---|---|
| PDFBox ainda carregar muito de um PDF escaneado grande | Teste com JVM filho de 96 MB abrindo um PDF sintético de 256 MB; medição do PDF real |
| `ReaderModel` ter muitos pontos presos ao workspace | `ReaderSource` isola as chamadas; o `MaterialSource` fica idêntico e os testes atuais do leitor continuam |
| Varredura lenta com milhares de arquivos | Só tamanho e data; teste com 5 000 arquivos fictícios; trabalho pesado em fila |
| Perder progresso por varredura errada | Nunca remover: `missing` é marca; pasta fora do ar não muda nada; testes de cancelar/interromper |
| Windows: arquivo aberto trava | `release` ao fechar o leitor; chave com tamanho/data; teste do cache |

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 PDF aberto direto"] --> U4
  U2["UNIT-2 acervo.db"] --> U3["UNIT-3 Núcleo: varredura e regras"]
  U3 --> U4["UNIT-4 Leitor de livros"]
  U4 --> U5["UNIT-5 Telas e navegação"]
  U5 --> U6["UNIT-6 Fechamento"]
```

| Unit | O que entrega | Requisitos |
|---|---|---|
| UNIT-1 | PDF aberto direto, chave por caminho+tamanho+data, `release`, `title`, teste de memória | FR-16, NFR-1, NFR-8 |
| UNIT-2 | `acervo.db`: migração, porta, SQL, banco e sessão com só leitura e migração com cópia | FR-18, FR-19, NFR-6 |
| UNIT-3 | Portas de arquivo e desktop, varredura, regras (editado, movido, sumido, pasta fora do ar), nome e capa, abrir, estado | FR-3..FR-13, FR-17, NFR-2..NFR-4 |
| UNIT-4 | `ReaderSource`, leitor de livros, estado por livro, seleção só com Copiar | FR-14, FR-15, FR-20, FR-21 |
| UNIT-5 | Tela Acervo, cartões, menu, diálogos, seletor de pasta, navegação, capturas dos dois temas | FR-1, FR-2, FR-10..FR-13 (tela), NFR-5 |
| UNIT-6 | Medição com o PDF real, guia de estilo, codekb, backlog, `make check` | todos |
