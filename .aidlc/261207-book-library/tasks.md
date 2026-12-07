# Tasks — book-library

## 2.9 Delivery plan

- **Verification command:** `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` por unit; `make check` no fim da intent (proposto 2026-12-07, a aprovar).
- Ordem pelo DAG do `design.md`. Um commit por unit, no mínimo, direto na `main`, cada um só depois da autorização do dono (nesta entrega: `git add`, `status`/`diff --stat`, explicação em português simples e pergunta curta; nunca `git commit` sem o sim). CI: esperar o `CI (kmp)` anterior ficar verde antes de outro push com código.
- Provas pedidas: M-21/M-43 (pastas temporárias apagadas, nada de dado real), M-44 (leituras do leitor de materiais iguais ao código anterior: `MaterialSource` não muda comportamento), M-41/M-45 (migração com cópia), teste de memória com PDF sintético grande, teste de edição de PDF (acrescentar índice) e reescaneamento.

### BOLT-1 — Units: UNIT-1, UNIT-2, UNIT-3 — dados e núcleo
Goal: o catálogo existe, varre, reconhece mudanças e abre PDFs grandes sem memória extra. DoD: testes de dados e núcleo verdes. Risco: regras de varredura; mitigado por testes de tabela e de cenário com pastas temporárias.

### BOLT-2 — Units: UNIT-4, UNIT-5, UNIT-6 — leitor, telas e fechamento
Goal: a pessoa escolhe a pasta, vê os livros, lê e retoma. DoD: testes de interface, capturas nos dois temas, `make check`, medição real. Risco: acoplamento do leitor ao workspace.

## Tasks

### UNIT-1 PDF aberto direto   Status: verified (2026-12-07, exit 0)
Plano de código (a aprovar): `core/.../reader/PdfDocuments.kt` (`title`, `release`); `data/.../PdfBoxDocuments.kt` (abertura por arquivo, chave, `release`, `title`); testes `PdfBoxDocumentsTest`, `LargePdfTest` e o gerador `SyntheticPdf` (só em teste).
- [x] T-1.1 `load` por arquivo e chave `caminho|tamanho|data`; `release(path)` — covers FR-16, NFR-8 — test: arquivo reescrito é relido; `release` solta o arquivo
- [x] T-1.2 `title(path)` dos metadados — covers FR-5 — test: PDF com e sem título
- [x] T-1.3 Gerador de PDF sintético em fluxo (n páginas, N MB de lixo) — covers NFR-1 — test: PDFBox lê o gerado; apagado ao fim (M-43)
- [x] T-1.4 Teste de memória: JVM filho com `-Xmx96m` abre, lê o tamanho das páginas e desenha a página 1 de um PDF de 256 MB — covers FR-16, NFR-1 — test: o código antigo falharia (prova pelo `readBytes`)

### UNIT-2 Banco `acervo.db`   Status: verified (2026-12-07, exit 0)
Plano de código (a aprovar): `data/migrations/acervo/0000_init.sql`; `data/build.gradle.kts` (`GeneratedMigrations.acervo`); `core/.../store/AcervoStore.kt` (porta, linhas, `AcervoFiles`) e `StoreFactory`; `data/.../SqlAcervoStore.kt`; `BundledStoreFactory`; `KnownMigrations.acervo` e `MindCore`; `core/.../acervo/AcervoDatabase.kt` e `AcervoSession.kt`.
- [x] T-2.1 Migração `0000`: tabelas, `change`, `writer`, gatilhos (`DELETE` recusado) — covers FR-18 — test: `AcervoDatabaseTest` (gatilhos, `writer`, `change`)
- [x] T-2.2 Registro e migração: criar na primeira gravação, abrir, recusar revisão desconhecida, atualizar banco mais antigo com cópia — covers FR-19 — test: migração de banco (nova e desconhecida), leitura sem criar arquivo
- [x] T-2.3 `SqlAcervoStore` (linhas e escritas numa transação) — covers FR-4, FR-15 (dados) — test: leitura depois de escrita
- [x] T-2.4 Classificação de colunas: toda coluna viaja ou é local, num único lugar — covers FR-18 — test: `everyColumnIsClassified`
- [x] T-2.5 A troca de workspaces e a de coleções não leem o `acervo.db` — covers NFR-6 — test

### UNIT-3 Núcleo: varredura e regras   Status: verified (2026-12-07, exit 0)
Plano de código (a aprovar): `core/.../acervo/` (`BookFiles` porta, `BookRules`, `BookTitle`, `AcervoScanner`, `AcervoService`, `AcervoModels`), `core/.../AcervoApi.kt` e `CoreApi.kt`; `data/.../desktopMain/DesktopBookFiles.kt` e `actual` do Android (sem acervo); testes em `core` (com portas falsas) e `data` (pastas reais temporárias).
- [x] T-3.1 Regras puras: nome (`titleOf`), capa, estado, classificação de arquivo (PDF, outro formato, oculto) — covers FR-3..FR-6 — test: tabelas de casos
- [x] T-3.2 Varredura: novo, igual, editado, sumido, movido, voltou, pasta fora do ar — covers FR-3, FR-4, FR-7..FR-10 — test: cenários com portas falsas e contagem de leituras
- [x] T-3.3 Trabalho pesado em fila (hash, capa, título, índice), cancelável, consistente — covers NFR-3, NFR-4 — test: cancelar no meio não perde nem corrompe
- [x] T-3.4 PDF protegido e corrompido não interrompem; etiquetas — covers FR-12 — test: PDFs de teste
- [x] T-3.5 Remover, zerar progresso, abrir (hash sob demanda, "editado na hora"), estado por livro — covers FR-9, FR-11, FR-15 — test: serviço
- [x] T-3.6 Desktop: lista recursiva sem ocultos, SHA-256 em fluxo, OPF, `cover.jpg`, cache de capas — covers FR-3, FR-5, FR-6, FR-17 — test: pasta real temporária; árvore igual antes e depois (FR-17)
- [x] T-3.7 Editar um PDF sintético (acrescentar índice) e reescanear: mantém uid e progresso, relê índice, capa e título; os não editados não são relidos — covers FR-7 — test: ponta a ponta com PDF real de PDFBox
- [x] T-3.8 5 000 PDFs fictícios: reescaneamento sem ler arquivo e rápido — covers NFR-2 — test: contagem e tempo

### UNIT-4 Leitor de livros   Status: in progress (T-4.5 segue na UNIT-5, junto das telas)
Plano de código (a aprovar): `ui/.../ReaderSource.kt` (interface, `MaterialSource`, `BookSource`), `ReaderModel.kt`, `ReaderSelection.kt`, `ReaderScreen.kt`, `SelectionBar.kt`, `ReaderPanel.kt`, `ReaderWindows.kt`, `ReadingMode.kt`; `ReaderTarget` ganha o livro.
- [x] T-4.1 `ReaderSource` e `MaterialSource` com o comportamento de hoje — covers M-44 — test: os testes atuais do leitor passam sem mudança; leituras iguais
- [x] T-4.2 `BookSource` sobre `core.acervo` (info, outline, página, layout, busca, posição) — covers FR-14, FR-16 — test: leitor de um livro de teste
- [x] T-4.3 Estado por livro: página, zoom e modo lembrados e devolvidos; o modo global não muda; só leitura não grava — covers FR-15 — test: reabrir; global intacto
- [x] T-4.4 Seleção só com Copiar; sem tempo de leitura nem escrita em workspace — covers FR-14, FR-20 — test: barra de seleção; `workspace.db` intacto
- [ ] T-4.5 Janela à parte por livro e "Voltar" — covers FR-14 — test: janelas

### UNIT-5 Telas e navegação   Status: pending
Plano de código (a aprovar): `ui/.../AcervoModel.kt`, `AcervoScreen.kt`, `BookCard.kt`, `AcervoDialogs.kt`, `AcervoFolder.kt` (+ `FolderPicker.desktop.kt`), `Section.kt`, `MenuEntry.kt`, `AppModel.kt`, `WorkspacesScreen.kt`, `MindApp.kt`, `ShellModels.kt`.
- [ ] T-5.1 Navegação: entrada do menu, botão em Workspaces, voltar — covers FR-1, FR-21 — test: de dentro e de fora do workspace; Android sem entrada
- [ ] T-5.2 Escolher pasta (seletor e campo), preferência do aparelho — covers FR-2 — test: pasta inválida recusada
- [ ] T-5.3 Catálogo: cartões, busca, ordem, cabeçalho com contagens e aviso de outros formatos — covers FR-4, FR-13 — test: tela
- [ ] T-5.4 Reescanear com progresso e cancelar; capas em segundo plano — covers FR-3, NFR-3 — test: tela com capas atrasadas
- [ ] T-5.5 Estados: não encontrado, pasta fora do ar, senha, corrompido, atualizado, duplicado — covers FR-9, FR-10, FR-12 — test: tela
- [ ] T-5.6 Menu e diálogos: abrir, janela, detalhes, zerar progresso, remover; só leitura desativa — covers FR-9, FR-11, FR-19 — test: diálogos
- [ ] T-5.7 Capturas nos dois temas e `check-ui-style` — covers NFR-5 — test: capturas

### UNIT-6 Fechamento   Status: pending
- [ ] T-6.1 Guia de estilo (cartão de livro e grade), codekb (`data-model`, `interactions`, `code-structure`), backlog (BL-61 feito, BL-62), roadmap
- [ ] T-6.2 Medição com o PDF real de 285 MB (memória e tempo de abertura da página 1), registrada em `construction/build-and-test.md` sem dados pessoais
- [ ] T-6.3 `make quality`, `make check` e CI verde na `main`
