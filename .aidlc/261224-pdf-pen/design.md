# Design — pdf-pen

## 2.5 Mockups

`mockups/reader-ink.html`, aprovado em 2026-12-24 com a variante **B** (barra flutuante vertical à direita das páginas, também no modo leitura).

## 2.6 Domain design

### Anotação

Uma linha por traço ou forma (`InkMark`): `uid` aleatório, documento, `page`, `data` (JSON: tipo, pontos ou retângulo, cor, espessura, opacidade, brilho), `created_at`, `deleted_at`. Pontos em **pontos da página** (a unidade de `PageSize`), independentes de zoom e densidade. A ordem de desenho é `created_at`, `uid`. Temporária só existe na memória.

```mermaid
erDiagram
  material ||--o{ ink : "workspace.db (0015)"
  book ||--o{ book_ink : "acervo.db (0003)"
```

*Duas tabelas iguais; a do Acervo liga por `book_uid`.*

### Componentes

```mermaid
flowchart LR
  G["InkGestures (caneta, mouse)"] --> M["InkModel (modo, ferramenta, seleção, desfazer)"]
  M --> C["InkCanvas (por página)"]
  M --> A["InkApi (load, save)"]
  A --> W[("workspace.db")]
  A --> B[("acervo.db")]
  W --> S["sincronização"]
  B --> S
```

*A tela fala só com o `InkModel`; o `InkModel` só com a `InkApi`.*

- `core`: `InkApi.load(documento)` e `InkApi.save(documento, marcas)` (insere, altera ou marca apagada); documento = material de um workspace ou livro do Acervo. `ReaderSource` expõe as duas.
- `ui/reader`: geometria pura (toque da borracha, área de seleção, mover, redimensionar), histórico, modelo, desenho e gestos. Nas pastas já existentes; o `AnnotationHistory` atual (sem uso) passa a ter desfazer e refazer por estado anterior e posterior.
- Barra: `ui/app/InkBar.kt`, só com `ui/controls`; a paleta de tinta entra em `ui/theme` (cor de conteúdo, igual nos dois temas, como `RatingColors`).

### Decisões

- **ADR-1: uma linha por traço**, não um documento por página. A sincronização já resolve por linha: criações somam, a mesma marca mexida nos dois lados fica com a mais recente. Desfazer a borracha só limpa `deleted_at`, por isso sem "apagado vence".
- **ADR-2: tabela nova em cada banco**, aditiva, com os gatilhos das outras tabelas sincronizadas. Leituras existentes não mudam (M-44). Protocolo de sincronização passa de 6 para 7: aparelho antigo é recusado com o aviso que já existe.
- **ADR-3: gestos num modificador próprio**, visto antes dos atuais. Em Navegar, a caneta passa a seguir o caminho do dedo; em Escrita, caneta e mouse são consumidos pela anotação, o dedo segue rolando e dando zoom, sem selecionar texto, e é ignorado enquanto a caneta toca.
- **ADR-4: botão da caneta por evento**: apertar no meio do traço encerra o traço e passa a apagar; soltar volta. Ponta de borracha é o tipo de ponteiro `Eraser`.

### Limites

No desktop o Java não distingue caneta de mouse: a caneta age como mouse (em Navegar seleciona texto, não rola) e o botão dela apaga se o sistema o mapear como botão direito. S Pen real não é testável aqui.
