# Estrutura do código

Status: draft · Confiança: alta

| Caminho | Conteúdo |
|---|---|
| `core/src/commonMain/.../core/` | contrato (`contract/`), portas (`store/`), e uma pasta por assunto: `study`, `fsrs`, `practice`, `notebook`, `time`, `stats`, `library`, `ingestion`, `analysis`, `generation`, `review`, `authoring`, `assist`, `chat`, `importing`, `images`, `reader`, `backup`, `sync`, `settings`, `update`, `llm`, `topics`, `workspaces` |
| `data/src/commonMain` | SQLite sobre SQLDelight (`Sql*.kt`, `sqldelight/`), migrações |
| `data/src/jvmShared` | arquivos, DOCX e XLSX, páginas web, backup `.zip`, chave do provedor, sincronização |
| `data/src/desktopMain` | PDFBox (leitura e índice), Tesseract (OCR, com dados em `resources/tessdata`), mDNS, abrir arquivo original |
| `data/src/androidMain` | PDFium (`PdfiumDocuments`, o leitor no Android), descoberta na rede do Android |
| `core/.../core/acervo`, `core/.../core/reader/PdfReading.kt` | Acervo (catálogo de livros de uma pasta do aparelho): sessão do `acervo.db`, varredura (`AcervoScan`), serviço e leitor de livros; `PdfReading` é a leitura de PDF por caminho que materiais e livros compartilham |
| `core/.../core/acervo/CoreAcervoLog.kt`, `core/.../core/sync/AcervoSync.kt` | o catálogo como a sincronização o vê; capas e fila dos livros pedidos |
| `data/.../FolderBookFiles.kt` (`jvmShared`) | a pasta de livros no desktop e no Android |
| `data/migrations/{app,workspace}` | SQL das migrações; uma migração publicada nunca é editada |
| `ui/src/commonMain/.../ui/app` | telas e seus modelos |
| `ui/.../app/Acervo*.kt`, `BookCard.kt`, `BookWindows.kt`, `ReaderSource.kt` | tela do Acervo, cartões, janelas de livros; `ReaderSource` separa material (`MaterialSource`) de livro (`BookSource`) no leitor |
| `ui/.../app/OpenPdfs.kt`, `PdfTabs.kt`, `PdfScreen.kt`, `PdfKeys.kt` | PDFs abertos (livros e materiais de qualquer workspace) numa lista do `AppModel`: abas no leitor, botão "Abertos (n)", lista lembrada por pasta de dados (preferência `openPdfs#<pasta>`) e atalhos Ctrl+Tab/Ctrl+W; só o PDF visível tem composição |
| `ui/.../app/PdfPicker.kt` | seletor "Abrir outro PDF" ("+" depois das abas, item no "Abertos", Ctrl+T): livros do Acervo e materiais PDF do workspace aberto, recentes primeiro, com busca; listar não abre nenhum arquivo |
| `ui/.../app/ReadingView.kt`, `ReadingOverlay.kt`, `ImmersiveScreen*.kt` | modo leitura (só as páginas, etiqueta e barra flutuante) e modo foco (barras do Android escondidas, `LocalWindowFullscreen` no PC); estado em `OpenPdfs.view` ou um por janela própria; `BackKey` é uma pilha de passos |
| `ui/src/commonMain/.../ui/controls` | controles próprios (botões, campos, seleção, menu de ações, tabela, painel lateral) |
| `ui/src/commonMain/.../ui/theme` | paletas Dracula e Alucard, letra e medidas |
| `desktopApp` | `Main.kt`, estado da janela, `SelfTest.kt` (autoteste do app empacotado) |
| `androidApp` | atividades, leitor com caneta (protótipo) |
| `fixtures/` | referências congeladas (`parity/`, `sync/`) e arquivos de exemplo (`pdfs/`, `docx/`) |
| `scripts/` | checagem de cabeçalhos e do padrão visual |
