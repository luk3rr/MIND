# Tasks — pdf-text-selection

## 2.9 Delivery plan

- **Verification command:** `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` por unit (só os módulos tocados); `make check` no fim (a aprovar, 2026-12-06).
- Um commit por unit, no mínimo, direto na `main`, com a explicação em português simples no chat (M-36, memória de commit); push depois de `git fetch` e rebase na `origin/main`, esperando o `CI (kmp)` anterior terminar.
- Planos de código por unit aprovados pelo dono antes de cada unit (`plan_approval=on`).
- Testes só com dados fictícios: PDFs de `fixtures/pdfs/`, pastas temporárias apagadas (M-21, M-43); `fixtures/parity/` intocável.

### BOLT-1 — UNIT-1, UNIT-2: núcleo e dados
Goal: o núcleo entrega a posição de cada caractere por página (texto ou OCR em cache) e confere citações que cruzam páginas. DoD: testes de núcleo e dados verdes, incluindo o Tesseract real no `scanned.pdf`.

### BOLT-2 — UNIT-3, UNIT-4, UNIT-5: tela
Goal: a pessoa seleciona direto, entre páginas, e age pela barra. DoD: testes de interface (gestos simulados), capturas dos dois temas, `make check`.

## Tasks

### UNIT-1 Núcleo   Status: verified (2026-12-06, exit 0)
Plano de código (a aprovar): `core/.../contract/ReaderDtos.kt` (`LayoutLine`, `PageLayout`), `contract/AuthoringDtos.kt` (`lastPage`, `ResolvedSource.page`), `core/.../reader/PdfDocuments.kt` (`layoutGlyphs`), novo `core/.../reader/PageLayouts.kt` (glyphs → linhas com bordas), `ReaderService.kt` (`layout`), `core/.../ReaderApi.kt`, `authoring/AuthoringService.kt` (páginas e junção), `store/AuthoringStore` se preciso, `CoreApi.close`; testes em `core/src/commonTest`.
- [x] T-1.1 `pageLayout(glyphs)`: bordas por caractere, ligaduras repartidas, espaços entre palavras e linhas — covers FR-5 — test: casos de glifos simulados
- [x] T-1.2 `reader:layout` no serviço e na API, com `recognized` — covers FR-1, FR-11 — test: `ReaderServiceTest` com documentos simulados
- [x] T-1.3 `lastPage` e `PlacedSource` interno (a página não vai ao contrato: o replay de paridade compara a resposta de `source:resolve`); busca em várias páginas e junção na quebra; `create` grava a página do chunk — covers FR-7, FR-9 — test: trecho inteiro na 2ª página, trecho que cruza a quebra (FULL), trecho parcial, página sem chunk
- [x] T-1.4 Contrato: campos novos com padrão, JSON antigo continua válido — covers contratos — test: `ContractTest`, `ParityFixturesTest` sem diferença

### UNIT-2 Dados: OCR com caixas e cache   Status: verified (2026-12-06, exit 0)
Plano de código (a aprovar): `data/.../TesseractOcr.kt` (palavras com caixa e linha, `OcrWord`), novo `OcrCache.kt` (JSON por página, chave por arquivo), `PdfBoxDocuments.kt` (`layoutGlyphs`, `AutoCloseable`, motor e cache), `DesktopDocuments.kt` e `BundledStoreFactory.kt`/`FileExists.kt` (`pdfDocuments(dataDir)`), `MindCore.kt`, `CoreApi.close`; testes em `data/src/desktopTest`.
- [x] T-2.1 Palavras do Tesseract com caixa em pontos e linha (R-1) — covers FR-10 — test: `scanned.pdf` real, termos conhecidos com caixas dentro da página
- [x] T-2.2 `layoutGlyphs`: página sem texto passa pelo OCR; com texto não — covers FR-11 — test: `long.pdf` não chama o motor, `scanned.pdf` chama
- [x] T-2.3 Cache em arquivo: grava, relê sem chamar o motor, refaz se estiver corrompido, chave muda com o arquivo — covers FR-10, M-43 — test: pasta temporária apagada
- [x] T-2.4 `pdfDocuments(dataDir)` ligado, fechamento no `close` — covers FR-10
- [x] T-2.5 A pasta `cache/` só nasce em pasta liberada para gravação (em pasta somente leitura a página escaneada não é lida: `layoutGlyphs(recognize=false)`), fica fora de backup e de sincronização como a `tessdata` — covers M-10, M-45 — test: `ScannedLayoutTest`, `ReaderServiceTest`

### UNIT-3 Modelo da seleção na tela   Status: verified (2026-12-06, exit 0)
Plano de código (a aprovar): novo `ui/.../app/TextSelection.kt` (`TextPos`, ancora e foco, palavra, linha, texto, páginas, retângulos por página), `PageGeometry.kt` (limites de página na área e conversão), `ReaderSelection.kt` (ganha texto e trecho; `active` e `toggle` saem na UNIT-4 junto com o botão, para cada unit compilar), `ReaderModel.kt` (`layoutOf(page)` com cache e estado "Lendo a página…"); testes em `ui/src/desktopTest`.
- [x] T-3.1 `TextSelection`: ordem, palavra, linha, extensão com shift, texto entre páginas, retângulos por linha — covers FR-1..FR-3, FR-5 — test: unidade pura
- [x] T-3.2 `PageGeometry`: ponto da área → (página, ponto), mais próxima entre páginas — covers FR-2 — test: unidade pura
- [x] T-3.3 `ReaderModel.layoutOf` com cache, indicador de leitura e falha — covers FR-10, FR-11, NFR-2 — test: leitor simulado

### UNIT-4 Gestos, realce e barra   Status: pending
Plano de código (a aprovar): `ReaderPages.kt` (gestos na área, realce, geometria, rolagem automática, Alt + arrastar), novo `SelectionBar.kt` (barra flutuante), `ReaderPanel.kt` (sai o `SelectionPanel` do painel), `ReaderToolbar.kt` (sai o botão de marcar), `ReaderKeys.kt` (Ctrl+C, Esc, dica), `ReaderScreen.kt` (dica e barra), `SelectionGeneration.kt` e `SelectionGenerationDialog.kt` (intervalo de páginas), `NovoItemModel.kt` (`lastPage`); `docs/guides/style-guide.md` (barra); testes de interface.
- [ ] T-4.1 Gestos: arrastar, duplo, triplo, shift+clique, clique limpa, no modo contínuo e por página — covers FR-1..FR-3 — test: `PdfTextSelectionTest` com leitor simulado
- [ ] T-4.2 Arrastar entre páginas com rolagem automática — covers FR-2 — test: seleção que termina na página seguinte
- [ ] T-4.3 Realce por página e barra junto ao fim, com contagem e intervalo, aviso de trecho grande — covers FR-4, FR-8 — test: tags e textos da barra
- [ ] T-4.4 Copiar, Ctrl+C, Esc (não durante a digitação), dica na faixa e botões — covers FR-4, FR-12, M-22 — test: `ReaderKeysTest` ampliado
- [ ] T-4.5 Alt + arrastar desenha a área; saem o botão e o modo; "Recortar imagem" do texto e da área, imagens como hoje — covers FR-6 — test: recorte, card com imagem, anexar
- [ ] T-4.6 Criar card e Gerar com o modelo com o trecho de várias páginas (página inicial e final, citação) — covers FR-7, FR-8, FR-9 — test: `SelectionGenerationTest` e card do trecho, `ReaderSelectionTest` adaptado
- [ ] T-4.7 Página sem texto: mensagem e Alt + arrastar valendo — covers FR-11

### UNIT-5 Capturas, guia e documentação   Status: pending
Plano de código (a aprovar): `ReaderScreenshots.kt` (cinco estados, dois temas), `docs/guides/style-guide.md`, codekb `interactions.md` e `data-model.md` (cache), `.aidlc/backlog.md` (BL-55), `state.md`.
- [ ] T-5.1 Capturas dos dois temas conferidas com o mockup — covers NFR-4
- [ ] T-5.2 Guia de estilo, codekb, backlog — covers docs
- [ ] T-5.3 `make check` completo e retrospectiva

## Registro de verificação
(preenchido na Construction)
