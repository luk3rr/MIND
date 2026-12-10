# Design — acervo-android

## 1.6 / 2.5 Mockups

`mockups/acervo-android.html` (sete telas, dois temas), aprovado em 2026-12-09.

## 2.6 Domain & components

```mermaid
flowchart LR
  UI["ui: AcervoScreen / AcervoModel"] --> API["core: AcervoApi"]
  API --> SVC["AcervoService: varredura, cópias, pedidos"]
  SVC --> DB["acervo.db"]
  SVC --> FILES["BookFiles (jvmShared)"]
  ENG["SyncEngine"] --> SH["SharedDatabases: planning, collections, acervo"]
  ENG --> AS["AcervoSync: capas, fila, hashes"]
  AS --> Q["FileTransfers (a mesma fila dos originais)"]
  AS --> SVC
  HOST["SyncHost files/{hash}"] --> SVC
```

Legenda: o catálogo viaja pela troca de linhas; os arquivos, pela fila; a varredura continua só do aparelho.

### Dados (`acervo.db`, migração `0002_sync.sql`)

| Tabela | Colunas | Viaja |
|---|---|---|
| `book` | + `size`, `pages`, `cover_hash`, `cover_ext` | sim |
| `book_state` | como está | sim |
| `book_copy` (nova) | `uid` (`livro:writer`), `book_uid`, `device`, `device_name`, `created_at`, `deleted_at` | sim |
| `book_file` | + `rel_path` (caminho neste aparelho), `hash`, `managed` (criado pelo app) | não |
| `book_wish` (nova) | `book_uid`, `asked_at` | não |
| `sync_log`, `sync_peer`, `sync_discarded` | como nas coleções | não |

A migração copia `book.rel_path` para `book_file.rel_path` e preenche `size` e `pages`. `book.rel_path` passa a ser
só a sugestão de nome para quem baixar.

### Regras

- **Varredura (PC):** compara só os livros que têm `book_file` aqui. Um PDF novo cujo hash é de um livro sem arquivo
  aqui é anexado a ele. "Pasta fora do ar" considera só os livros com arquivo aqui.
- **Cópias:** o aparelho marca a própria linha em `book_copy` quando o arquivo aparece e a apaga (marca) quando some.
- **Depois de cada troca (`AcervoSync.reconcile`):** (1) o arquivo de um livro apagado cujo hash é de um livro vivo sem
  arquivo aqui muda para ele; (2) os demais arquivos `managed` e intocados de livros apagados são removidos; (3) dois
  livros vivos de mesmo hash, em aparelhos diferentes: quem tem o arquivo do `uid` maior apaga esse e anexa o arquivo
  ao `uid` menor, levando o progresso se for mais novo; (4) busca capas que faltam; (5) um arquivo `managed` com hash
  diferente do livro vira pedido; (6) põe na fila os pedidos.
- **Fila:** grupo `acervo`, chave `book/<uid>`, fontes = pareados visíveis; todo job é "pedido" (sem limite de 200 MB).
- **Chegada:** `.incoming/<hash>.part` dentro da pasta de destino (pasta oculta, fora da varredura), conferido, e movido
  para um nome livre (`MIND/<nome>.pdf` no PC, `<dataDir>/books/` no Android).
- **Pasta no PC:** continua preferência do aparelho; a interface a entrega ao núcleo (`acervo.useFolder`) para a fila,
  o hash em segundo plano e o envio.

```mermaid
sequenceDiagram
  participant T as Tablet
  participant P as PC
  P->>P: hash, tamanho e capa em segundo plano
  T->>P: troca do banco "acervo"
  T->>P: files/{capa}
  T->>T: pedido guardado (book_wish)
  T->>P: files/{hash}?from=N
  T->>T: confere, grava, marca book_copy
  T->>P: troca: este tablet tem o livro
```

### ADRs

- ADR-1: caminho local em `book_file`, não no que viaja; um caminho de um aparelho não vale no outro.
- ADR-2: uma tabela de cópias que viaja, em vez de perguntar aos pares: o cartão diz onde está com o outro desligado.
- ADR-3: a mesma fila `FileTransfers` dos originais: um arquivo por vez no total, mesma retomada e reserva.
- ADR-4: pedidos em tabela local: sobrevivem a reabrir o app (D-5) e não fazem outro aparelho baixar nada.

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 banco e troca"] --> U2["UNIT-2 regras do catálogo"]
  U2 --> U3["UNIT-3 sincronização e fila"]
  U3 --> U4["UNIT-4 telas e Android"]
  U4 --> U5["UNIT-5 provas e fechamento"]
```
