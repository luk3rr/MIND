# Design — pdf-text-selection

## 1.6 / 2.5 Mockups

`mockups/pdf-text-selection.html` (aprovado no gate 1, 2026-12-06): cinco abas (uma página, entre páginas, escaneada, Alt + arrastar, trecho grande e sem texto), nos temas Dracula e Alucard. As capturas finais saem de `ReaderScreenshots` (T-5.x) e se comparam a ele.

## 2.1 Base existente (codekb, relida só nesta parte)

```mermaid
flowchart LR
  P[PdfBoxDocuments: glyphs] --> RS[ReaderService]
  RS -->|reader:text, reader:search, reader:locate| UI
  UI[ReaderPages: SelectionLayer por página] --> SEL[ReaderSelection: retangulo]
  SEL --> BAR[SelectionPanel: card, gerar, copiar, recortar]
  OCR[TesseractOcr: texto e confianca] -.so na importacao.-> CH[(chunk.text)]
```

- Hoje: `SelectionLayer` (em `ReaderPages.kt`) liga um `pointerInput` por página só com o botão de marcar ativo; `ReaderSelection.choose` lê `reader:text` da página e filtra as linhas pelo retângulo; `PickedArea(page, area, text)` guarda uma página só.
- O arrastar com o mouse não rola a página (roda, barra e teclas j/k rolam), então o gesto está livre.
- Citação: `ItemSource(materialId, page, quote)` e `ResolveSourceInput(page, text)` olham os `chunk` de UMA página (`pageChunks`); `item.source_page` guarda uma página só. Nenhuma coluna nova é preciso (D-9).

## 2.6 Desenho

```mermaid
flowchart TB
  subgraph core
    G[Glyph caracteres com caixa] --> L[pageLayout: linhas com bordas por caractere]
    L --> API[reader:layout PageLayout]
    RES[AuthoringService.resolve com lastPage e juncao entre paginas]
  end
  subgraph data
    PB[PdfBoxDocuments.layoutGlyphs] -->|pagina sem texto| OC[OcrWords: Tesseract palavra a palavra]
    OC --> CA[(cache/ocr por arquivo e pagina)]
  end
  subgraph ui
    TS[TextSelection: ancora e foco em pagina, linha, deslocamento] --> HL[Realce por pagina]
    GE[Gestos na area: arrastar, duplo, triplo, shift, Alt, rolagem automatica] --> TS
    TS --> BAR2[Barra flutuante]
    BAR2 -->|trecho, pagina inicial e final| GEN[SelectionGeneration, NovoItem]
  end
  API --> TS
  PB --> API
  GEN --> RES
```

### Decisões técnicas

- ADR-1 (FR-1..FR-5): a posição de cada caractere vem de `reader:layout`, novo, que devolve por página `PageLayout(width, height, lines, recognized)`. `LayoutLine(text, edges, y, height)` tem `edges.size == text.length + 1`: o caractere `i` ocupa de `edges[i]` a `edges[i+1]` na horizontal, em pontos do PDF. O realce de um trecho de linha é um retângulo de `edges[a]` a `edges[b]`; o clique vira deslocamento por busca binária. Alternativas: caixa por palavra (não dá seleção fina) e pedir o texto por trecho ao núcleo (conversa demais durante o arrasto). O `reader:text` fica como está (testes e `locate`).
- ADR-2 (FR-1, FR-2): a seleção é um par ancora-foco de `TextPos(page, line, offset)`, ordenado por (página, linha, deslocamento). O texto da seleção é calculado no cliente das linhas já carregadas (as páginas do meio, ainda não carregadas, são pedidas ao soltar, até o limite de 40 páginas por seleção). Ancora e foco ficam em `ReaderSelection` (que perde `active` e `toggle`).
- ADR-3 (FR-1, FR-2): os gestos de arrastar, clique e Alt vivem num único `pointerInput` na área do leitor (`reader-area`), não um por página, para que o arrasto atravesse páginas. Cada `PageView` informa seus limites na área (`onGloballyPositioned` → `PageGeometry`); a posição do ponteiro vira (página, ponto da página) e, entre páginas, usa a mais próxima. Com o ponteiro perto da borda de cima ou de baixo, a rolagem automática usa `spot.scroll` (a mesma das teclas); no modo por página, quando a rolagem não anda mais, passa para a página vizinha. O modificador (Alt) e o botão são lidos no evento de pressionar.
- ADR-4 (FR-6): a seleção de área passa a ser `picked` só por Alt + arrastar; o botão e a dica "Marque" saem do `ReaderToolbar`; os fluxos de recorte e anexo continuam em `ReaderSelection.cut` e `PictureAttachment`. Texto selecionado também oferece "Recortar imagem": usa a união das caixas das linhas, na página inicial.
- ADR-5 (FR-4): a barra flutuante é um único composable na área, posicionado junto ao ponto final da seleção quando a página dele está em tela, senão preso na borda de baixo da área. Substitui o `SelectionPanel` do painel lateral (que fica só com o resultado da geração e o texto do trecho).
- ADR-6 (FR-9): `ResolveSourceInput` e `ItemSource` ganham `lastPage: Int? = null` (padrão, o contrato antigo vale); `AuthoringService.resolve` busca nos chunks de `page..lastPage` e, para cada par de páginas vizinhas, num texto juntado do último chunk de uma com o primeiro da outra; devolve a página do chunk onde o trecho começa por um tipo interno (`PlacedSource`; ela não entra em `ResolvedSource` para não mudar a resposta de `source:resolve`, que o replay de paridade compara) e `create` grava essa página em `source_page`. Alternativas: coluna `source_page_to` (migração, sincronização, filtros: recusada pelo dono) e cortar na quebra (perde frases).
- ADR-7 (FR-10, FR-11): `PdfDocuments.layoutGlyphs(path, page)` tem implementação padrão `glyphs(path, page)`; o `PdfBoxDocuments` a sobrescreve: se a página tem menos de 20 caracteres de texto (o mesmo corte da importação) e há motor de OCR, renderiza a página a 200 dpi em tons de cinza, lê as palavras do Tesseract com sua caixa e linha e as converte em `Glyph` (cada palavra reparte sua caixa em partes iguais entre os caracteres; um espaço sem caixa entre palavras da mesma linha). A busca e o `locate` continuam em `glyphs` (nunca disparam OCR de um documento inteiro).
- ADR-8 (FR-10): o cache de OCR é um arquivo JSON por página em `<pasta de dados>/cache/ocr/<chave>/<página>.json`, onde `<chave>` é o SHA-256 de caminho, tamanho e data do PDF; escrito atomicamente; refeito se faltar ou estiver ilegível; fora de backup e de sincronização (é derivado). O `PdfBoxDocuments` recebe a pasta e o motor (`OcrEngine?`) e passa a ser `AutoCloseable` (fecha o Tesseract e os documentos); `DefaultCoreApi.close` o fecha.
- ADR-9 (FR-4, FR-12): Ctrl+C e Esc entram em `ReaderKeys` e valem só quando não se digita (`model.typing`), como as teclas do vim; a dica da faixa ganha "arraste: selecionar · Alt + arrastar: área · Ctrl+C: copiar".

### Contratos novos ou mudados

| Contrato | Mudança |
|---|---|
| `reader:layout` (`ReaderPageInput` → `PageLayout`) | novo; `LayoutLine`, `PageLayout` serializáveis |
| `ResolveSourceInput`, `ItemSource` | campo `lastPage: Int? = null` |
| `ResolvedSource` | sem mudança (a página fica interna ao núcleo) |
| `PdfDocuments` (porta) | `layoutGlyphs(path, page)` com padrão |
| `pdfDocuments(dataDir)` (expect) | recebe a pasta de dados |
| `SelectionRequest`, geração | sem mudança (a página é a inicial; o trecho já é só texto) |

Nada muda no banco, na sincronização, no formato de backup nem no pacote de paridade (`fixtures/parity/` intocável, M-39); o teste de contrato cobre os campos novos com padrão.

## 2.7 Units

| Unit | Conteúdo | Depende de | Cobre |
|---|---|---|---|
| UNIT-1 | Núcleo: `PageLayout` e `reader:layout`; citação entre páginas (`lastPage`, junção, `ResolvedSource.page`) | - | FR-5, FR-7, FR-9 (núcleo) |
| UNIT-2 | Dados: OCR com caixas de palavras, cache em arquivo, `PdfBoxDocuments` fecha e recebe a pasta | UNIT-1 | FR-10, FR-11, NFR-3 |
| UNIT-3 | UI: modelo da seleção (posição, palavra, linha, texto, páginas), `PageGeometry`, geometria e testes sem gestos | UNIT-1 | FR-1, FR-2, FR-3, FR-5, NFR-2 |
| UNIT-4 | UI: gestos na área, realce, rolagem automática, barra flutuante, Alt + arrastar, saída do botão, teclas e dica, geração e card com intervalo de páginas | UNIT-3 | FR-1..FR-4, FR-6..FR-8, FR-12 |
| UNIT-5 | Capturas nos dois temas, guia de estilo, codekb, backlog, `make check` e retrospectiva | UNIT-2, UNIT-4 | NFR-4, docs |

```mermaid
flowchart LR
  U1[UNIT-1 nucleo] --> U2[UNIT-2 OCR e cache]
  U1 --> U3[UNIT-3 modelo da selecao]
  U3 --> U4[UNIT-4 gestos e barra]
  U2 --> U5[UNIT-5 capturas e docs]
  U4 --> U5
```

## 2.8 Contratos

Ver a tabela acima; `LayoutLine(text: String, edges: List<Double>, y: Double, height: Double)` e `PageLayout(width: Double, height: Double, lines: List<LayoutLine>, recognized: Boolean)`.

## Riscos

- R-1: as caixas do Tesseract e a API de iteração por palavra do JavaCPP (`ResultIterator`) precisam ser provadas no `fixtures/pdfs/scanned.pdf` na UNIT-2; plano B: caixas por linha com bordas repartidas pelo comprimento do texto.
- R-2: Alt + arrastar pode ser tomado pelo gerenciador de janelas em alguns ambientes Linux (A-3); o caminho "Recortar imagem" do texto selecionado cobre o caso.
- R-3: rolagem automática no arrasto em modo por página depende de a rolagem informar que não anda mais; provar em teste de interface com leitor simulado.
- R-4: a suavidade do arrasto e a rolagem automática percebidas a olho no app real não se provam por teste (como na BL-54); fica registrado.
- R-5: a pasta `cache/` na raiz da pasta de dados só pode nascer em pasta liberada para gravação (a proteção de gravação, M-10): em pasta somente leitura o núcleo manda `recognize=false` e a página escaneada fica sem texto selecionável. A `tessdata` já vive ali (precedente).
