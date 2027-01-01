# Tarefas: outros formatos de livro no Acervo

## 2.9 Delivery plan

Verificação: `make quality && make check`

Cada bolt termina com a verificação verde e pode virar release. Sem walking skeleton separado (projeto existente).
Testes só com livros fictícios gerados no teste. Emulador: nunca o `emulator-5580` / AVD `mind_s24fe`.

| Bolt | Units | Entrega | Estimativa (tempo de agente) | Pronto quando |
|---|---|---|---|---|
| BOLT-1 | UNIT-1 | Todos os livros na lista | 3 a 4 h | 1 cartão por livro, progresso antigo intacto, sincronização em 11 |
| BOLT-2 | UNIT-2 e UNIT-3 | Ler EPUB no computador | 6 a 10 h | fluxo ler, fechar e voltar; lido; posição sincronizada |
| BOLT-3 | UNIT-4 | Tablet e celular | 2 a 3 h | baixar e ler nos emuladores |
| BOLT-4 | UNIT-5 | MOBI | 1 a 2 h | MOBI fictício lido |

As estimativas são aproximadas, incluem esperar o CI e não incluem os testes do dono em aparelhos reais. A UNIT-2 é a
mais incerta (MuPDF no Windows).

## Tasks

### UNIT-1: todos os livros na lista

- [x] T-1.1 Migração `acervo/0005` (`book_format`, `book_position`, chaves por formato, cópia antes, interrupção) — FR-3, NFR-6; teste de migração com catálogo fictício
- [x] T-1.2 Listagem de todos os formatos e proteção de pasta não montada — FR-1, NFR-4; `FolderBookFilesTest`
- [x] T-1.3 Varredura que agrupa formatos e acompanha adição, remoção, edição e mudança de lugar — FR-2, FR-6; testes da varredura
- [x] T-1.4 Título, autor, capa (`metadata.opf`, `cover.jpg`) e estados sem abrir o arquivo — FR-7, FR-16; testes do núcleo
- [x] T-1.5 Cópia e nomes de arquivo com a extensão certa (hoje sempre `.pdf`) — FR-17; testes de cópia
- [x] T-1.6 Sincronização das tabelas novas, protocolo 11 e recusa de versão — FR-18, NFR-7; testes com dois aparelhos e sequências de semente fixa [mem: M-42]
- [x] T-1.7 Cartões com selos de formato e tamanho igual, resumo sem "ignorados" — FR-4; teste de tela
- [x] T-1.8 Links de página (menções e MCP) só para livro com PDF; documentos e codekb — testes do MCP

**UNIT-1 verificada em 2026-12-31** (`make quality && make check`). Arquivos principais: `data/migrations/acervo/0005_book_formats.sql`,
`core/.../acervo/{AcervoScan,AcervoFill,CatalogWrites,CatalogRows,BookFormats,AcervoCopies,AcervoService}.kt`,
`SqlAcervoStore.kt`, `FolderBookFiles.kt`, `BookCard.kt`. Desvios do desenho: (1) o hash e o tamanho de cada arquivo ficam só em
`book_format`; `book.content_hash` não é mais escrito. (2) `BookFormats.READABLE` diz o que abre (só PDF até a UNIT-3).
(3) O pedido e a remoção de cópia ainda valem para o livro inteiro (o formato que abre); por formato é a T-4.2.
(4) "Protegido (DRM)" entra com o motor (T-2.5).

### UNIT-2: motor MuPDF

- [x] T-2.1 Dependência Android `fitz`, teste no emulador de abrir e desenhar um EPUB fictício — NFR-3
- [x] T-2.2 Build dos natives no CI (Linux e Windows), tag fixa, cache, sem fontes CJK se não fizer falta — ADR-2, NFR-5
- [x] T-2.3 Porta `ReflowDocuments` e implementação comum, com trava por documento — FR-8; testes no computador
- [x] T-2.4 Posição por texto pela ligação Java, cores por tema, sumário e busca — FR-9 a FR-12; testes com letras e telas diferentes
- [x] T-2.5 Livros hostis: script, rede, zip-bomba, caminho com `..`, DRM, arquivo quebrado, proteção contra queda — NFR-1; testes
- [x] T-2.6 `LICENSES.md`, tamanhos dos instaladores e do APK, metas de tempo e memória — NFR-2, NFR-3, NFR-5

Portão: se o motor não abrir nos três sistemas ou não cumprir as metas, parar e voltar ao dono.

**UNIT-2 verificada em 2026-12-31** (`make quality && make check`, `mind --self-test` no pacote, teste no emulador).
Arquivos principais: `scripts/build-mupdf.sh`, `core/.../reader/ReflowDocuments.kt`,
`data/.../{MuPdfDocuments,BookGuard,OpeningNotes}.kt` (comuns a computador e Android).

Medido com EPUB fictício de cerca de 5 MB e 300 capítulos: primeira página em 0,22 s no computador e 0,25 s no
emulador x86_64; virar página em 26 ms e 40 ms. Biblioteca nativa: 19 MB (11 MB comprimida) no Linux. No APK os
quatro ABIs somam cerca de 41 MB sem compressão (o desenho estimava 21 MB).

Desvios e decisões: (1) DRM usa o código `PDF_PROTECTED` (a lista de códigos é congelada pelas fixtures), com a
mensagem "Protegido (DRM)."; (2) a diagramação é refeita reabrindo o livro (o estilo não se aplica a um documento já
diagramado); (3) o livro que derrubou o app fica bloqueado até o arquivo mudar; (4) Markdown fica no build porque o
motor não liga sem ele; (5) emoji, CJK e escritas históricas ficam sem fonte embutida. Não verificado: aparelho arm64
real.

### UNIT-3: ler EPUB no computador

- [x] T-3.1 Fonte do leitor para livro fluido: diagramação pelo tamanho da janela e posição — FR-8, FR-12; testes do núcleo
- [x] T-3.2 Painel "Aa", preferências do aparelho — FR-11; teste de tela
- [x] T-3.3 Sumário, busca, abas, modo leitura, contínuo; sem seleção e caneta — FR-9, FR-10; testes de tela
- [x] T-3.4 Continuar, porcentagem e marca de lido automática e manual — FR-12 a FR-14, FR-18; testes
- [x] T-3.5 "Abrir como…" e formato lembrado — FR-5; teste de tela
- [x] T-3.6 Título, autor e capa de dentro do arquivo para livro solto — FR-7; teste

**UNIT-3 verificada em 2026-12-31** (`make quality && make check` e o app real numa tela virtual com um EPUB fictício:
capa, título, leitura, sumário, letra, cor da página, busca, contínuo e retomada).
Arquivos principais: `core/.../acervo/{BookReader,AcervoService,AcervoFill}.kt`, `data/.../BookDocuments.kt`,
`ui/.../app/{FlowingBook,ReaderModel,ReaderScreen,ReaderToolbar,AcervoModel,BookCard}.kt`.

Desvios e decisões: (1) o "Aa" abre os controles na própria barra, sem painel flutuante; (2) a página tem no máximo
720 de largura; (3) a busca é refeita a cada nova diagramação; (4) "Abrir como" guarda a escolha no aparelho e fecha a
aba do livro para reabrir no outro formato; o selo destacado do cartão continua sendo o formato usual; (5) o formato
escolhido não vale para os links de página, que seguem o PDF.

Depois da entrega (2027-01-01, pedido do dono): os atalhos de zoom (Ctrl + e −, Ctrl 0, Ctrl + roda) e a pinça mudam o
tamanho da letra em EPUB e MOBI; o toque duplo não mexe na letra.
Em seguida, também a pedido: selecionar e copiar texto em EPUB e MOBI (sem recorte de área; a seleção se desfaz quando
a página é diagramada de novo). Criar cards e questões do trecho continua no BL-123.

### UNIT-4: tablet e celular

- [x] T-4.1 Leitor com layout de telefone e tablet, toque nas laterais, barra e menu — FR-8, FR-11; testes de tela
- [x] T-4.2 Baixar, cancelar e remover por formato — FR-17; testes de cópia
- [x] T-4.3 Prova nos emuladores (nunca `mind_s24fe`), memória com livro grande — NFR-2, NFR-3

**UNIT-4 verificada em 2026-12-31** (`make quality && make check`; e no emulador próprio, com um MIND de computador
de dados temporários pareado: o livro fictício PDF + EPUB chegou num cartão só, foi pedido só o EPUB, aberto e lido em
tela de telefone e de tablet, com toque nas laterais, letra, sumário e o trecho mantido).
Arquivos principais: `core/.../acervo/{AcervoCopies,CatalogRows,BookModels}.kt`,
`ui/.../app/{ReaderCompactBar,ReaderScreen,ReaderTouch,BookCard,BookCopyViews}.kt`, `data/.../MuPdfDocuments.kt`.

Desvios e decisões: (1) a barra de telefone vale só para janela estreita sem teclado: janela estreita de computador
mantém todos os botões; (2) no telefone o zoom é por pinça e "Ajustar à largura" fica no "Mais"; (3) o campo da página
continua no topo do telefone; (4) um pedido por livro de cada vez: pedir outro formato troca o pedido; (5) remover
vale para um formato ou para todos os que o MIND guardou; (6) em página estreita as margens do livro são menores;
(7) toque nas laterais também vira a página de um PDF por página. Não verificado: aparelho real.
Fora do escopo, para depois: "Adicionar PDF" no celular ainda só aceita PDF.

### UNIT-5: MOBI

- [x] T-5.1 MOBI pelo mesmo leitor, DRM e ausência de sumário tratados — FR-15; testes com MOBI fictício
- [x] T-5.2 AZW3 com "Formato ainda não aberto"; documentos — FR-16; teste

**UNIT-5 verificada em 2026-12-31** (`make quality && make check`, com MOBI fictício no computador e no emulador:
abre, título e autor do arquivo, texto acentuado, trecho mantido, DRM recusado; AZW3 segue "Formato ainda não aberto").
Arquivos principais: `core/.../acervo/BookFormats.kt`, `data/.../{MobiNotes,MuPdfDocuments}.kt`,
`data/src/sharedTest/.../FictitiousMobi.kt`.

Desvios e decisões: (1) o motor monta o sumário pelos títulos do texto do MOBI; sem títulos, não há sumário; (2) o motor
não lê o cabeçalho do MOBI, então título e autor são lidos pelo MIND; (3) a capa de um MOBI solto é a primeira página,
não a imagem de capa do arquivo (com `cover.jpg` do Calibre, vale o `cover.jpg`); (4) MOBI com compressão HUFF/CDIC não
é lido pelo motor e mostra "Não foi possível abrir". Não verificado: MOBI real de Calibre ou Kindle.
