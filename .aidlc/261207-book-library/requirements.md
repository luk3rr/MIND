# Requirements — book-library

## Original request

(Reescrita, M-19.) Fase 1 da "Biblioteca de livros": um catálogo global do app (fora dos workspaces) com os PDFs de uma única pasta escolhida pela pessoa, mostrando capa e nome, para abrir qualquer livro no leitor de PDF existente, no desktop (Linux e Windows). Sem depender do Calibre, sem indexar o conteúdo, sem cópia entre aparelhos, sem Android e sem geração de cartões. O catálogo nasce pronto para sincronizar depois (como as coleções). PDFs grandes têm de abrir sem carregar o arquivo inteiro em memória. Progresso e modo de leitura ficam lembrados por livro.

## 1.1 Intent & stakeholders

- Dono do MIND, que mantém uma pasta grande de PDFs (livros, alguns escaneados e de centenas de MB) e quer abri-los e continuar de onde parou sem importá-los para um workspace.
- Valor: ler qualquer livro do disco no leitor do MIND, de qualquer workspace, sem cópia nem limite de importação, e voltar à página e ao modo de leitura em que estava.
- Nome na interface: **Acervo** (D-1, decisão do dono). No código: `Book`, `BookCatalog`. "Biblioteca" continua sendo a dos materiais do workspace.
- É a fase 1: só desktop (Linux e Windows) e só PDF.

## 1.4 Scope

### Dentro
- Tela **Acervo**, global do app (fora dos workspaces), aberta por uma entrada do menu lateral (dentro do workspace) e por um botão na tela Workspaces (D-2).
- Uma única pasta de acervo, escolhida na própria tela Acervo (seletor de pasta e campo para colar o caminho), guardada só neste aparelho; os livros ficam no catálogo pelo caminho relativo à pasta (D-6).
- Varredura recursiva (sem pastas ocultas) disparada só por botão, sem vigiar a pasta e sem indexar o conteúdo; só PDF (D-3); outros formatos são contados num aviso e não viram cartão (D-8); o catálogo tem o campo de formato.
- Catálogo de cartões com capa e nome; capa = página 1 renderizada e guardada em cache (ou a `cover.jpg` do Calibre quando existir); nome = título dos metadados do PDF, senão nome do arquivo (ou título do `metadata.opf`, ordem a fechar, D-7). Nada do Calibre é requisito.
- Busca por nome (mesmo controle da tela Workspaces) e ordem por nome, aberto por último ou mais recente na pasta (D-4).
- Reescaneamento percebe PDF editado, substituído, movido ou removido (D-5); cartão "Arquivo não encontrado" mantém o progresso; pasta fora do ar mostra aviso e não altera o catálogo (D-4b).
- Abrir o livro no leitor existente (no app com Voltar e em janela à parte), por abertura direta do arquivo, sem ler o PDF inteiro para a memória e sem o limite de 200 MB de importação (D-9).
- Progresso, zoom e modo de rolagem lembrados por livro; a identidade do livro é um registro próprio (id interno), com o hash do conteúdo só para detectar mudança e reconhecer arquivo movido (D-5).
- Banco novo `acervo.db`, local, já no formato pronto para sincronizar (uid, apagado por marca, log de mudanças, `writer`); sem protocolo nem troca (como as coleções).
- Mockups HTML nos dois temas (M-12, M-23), guia de estilo, codekb, backlog.

### Fora
- Android, cópia de livros entre aparelhos, sincronização de arquivos e do catálogo; EPUB, MOBI e outros formatos; indexação do conteúdo; OCR; geração de cards; recorte de imagem; destaques salvos (o banco só deixa o lugar pronto); pedir senha de PDF protegido; fusão de duplicados (D-10, D-11); várias pastas; vigiar a pasta; contar a leitura do livro no tempo de estudo de um workspace.
- Escrever qualquer coisa na pasta do acervo: ela é só de leitura para o app.

### Decisões do dono
Ver `audit.md` (D-1 a D-11).

### Assumptions & open questions
Ver 2.3.

## 2.1 Reuso da codekb

Brownfield com codekb atual (`.aidlc/codekb/MIND/`). Lido para esta intent: `data-model.md`, `docs/guides/style-guide.md` e as intents `261206-study-sets` (o `collections.db` é o molde do banco novo), `261206-reader-keys` e `261206-pdf-text-selection` (leitor). Achados que moldam o desenho:

- **Leitor preso ao workspace.** `ReaderModel(core, workspaceId, ReaderTarget(materialId))` chama `core.reader.*` com `(workspaceId, materialId)`; `ReaderService` resolve o arquivo pelo material e guarda a última página em `meta` do workspace. A seleção oferece copiar, criar card, gerar com o modelo e recortar imagem (todas precisam de workspace). O tempo de leitura (`core.time.activity`) também. O modo de rolagem é uma preferência global (`ReadingMode`); o zoom não é lembrado.
- **PDF lido inteiro para a memória.** `PdfBoxDocuments.load` faz `Loader.loadPDF(File(path).readBytes())` e mantém até 3 documentos abertos; `PdfReader.kt` (importação) também. O limite de 200 MB (`DEFAULT_MAX_UPLOAD_MB`) é só da importação.
- **Bancos acima dos workspaces.** `collections.db` (uid, `deleted_at`, `change`, `writer`, gatilhos, `CollectionsDatabase`, `CollectionsSession`, `StoreFactory.CollectionsFiles`, migrações geradas por `data/build.gradle.kts`) é o molde; ficam na pasta de dados.
- **Cache em arquivos.** `OcrCache` guarda arquivos refazíveis em `<dados>/cache/ocr`, com o caminho, o tamanho e a data de modificação no nome da pasta.
- **Preferências do aparelho.** `SessionMemory.preference/savePreference` (arquivo de propriedades do desktop) guarda o que é só do aparelho.
- **Navegação.** O menu lateral só existe em `Stage.Inside`; a tela de sincronização abre por cima da lista de workspaces com `syncOpen`, e o leitor abre em janela por `LocalPdfWindow`. O seletor de arquivos do desktop é `java.awt.FileDialog` (não escolhe pasta no Linux).
- Não há tabela, tela nem API de livro em nenhum lugar.

## 2.3 Requirements

### Functional
| ID | Requirement | Rationale | Acceptance criteria | Priority | Source |
|---|---|---|---|---|---|
| FR-1 | O menu lateral ganha a entrada **Acervo** (depois de Biblioteca, sem abas) e a tela Workspaces ganha o botão "Acervo"; abrem a mesma tela, que independe do workspace. | D-1, D-2 | Dentro de um workspace e fora dele a tela mostra o mesmo catálogo; voltar leva ao ponto de onde se veio | Must | D-1, D-2 |
| FR-2 | Sem pasta escolhida, a tela mostra "Escolher pasta": seletor de pasta do sistema e campo para colar o caminho. A pasta é guardada só neste aparelho (preferência do aparelho), nunca no `acervo.db`. Caminho inexistente é recusado com mensagem. | D-6 | Escolher grava a preferência; pasta inexistente não grava; o `acervo.db` não tem o caminho | Must | D-6 |
| FR-3 | "Reescanear" (e só ele) percorre a pasta recursivamente, sem entrar em pastas ocultas (nome com ponto), e lista os PDFs (extensão `.pdf`, sem diferenciar maiúsculas). Não segue atalhos de pasta (symlinks) que saiam da pasta. Mostra progresso e pode ser cancelado; a tela fica usável. Não há vigia de pasta. | D-4 | Dada uma árvore de teste, os PDFs de todos os níveis entram e os ocultos não; cancelar deixa o catálogo consistente | Must | D-4 |
| FR-4 | Cada PDF novo vira um livro com id interno (`uid`), caminho relativo à pasta, tamanho, data de modificação e formato `pdf`. Outros arquivos não viram livro: o cabeçalho conta quantos são de outros formatos e quais extensões (EPUB, MOBI...). | D-3, D-8 | Dados 3 PDFs e 2 EPUB, o catálogo tem 3 livros e o aviso diz 2 de outro formato | Must | D-3, D-8 |
| FR-5 | O nome do livro é, por prioridade: título do `metadata.opf` ao lado do PDF (Calibre), título dos metadados do PDF, nome do arquivo sem `.pdf`. Título em branco ou só de espaços não conta. Nada do Calibre é requisito. | D-7 | Tabela de casos das três fontes e das ausências | Must | D-7 |
| FR-6 | A capa é, por prioridade: `cover.jpg` ao lado do PDF (Calibre), página 1 do PDF desenhada. É feita em segundo plano depois da lista e guardada em cache (`<dados>/cache/acervo`); some e volta a ser feita se o cache for apagado. Sem capa possível, mostra capa genérica. | D-7 | Capa feita uma vez, reaproveitada na segunda varredura sem nova leitura; apagar o cache a refaz; PDF sem capa possível mostra a genérica | Must | D-7 |
| FR-7 | O reescaneamento compara cada PDF com o registro por tamanho e data de modificação, sem ler o arquivo. Igual: nada se relê. Diferente (editado): o hash, a capa, o título e o índice são relidos; o `uid`, o progresso e o modo de leitura ficam, e a página guardada é limitada ao novo total de páginas. | D-5 | Editar um PDF sintético (acrescentar um índice) e reescanear: o cartão mantém o uid e o progresso, o índice novo aparece no leitor, a capa e o título são refeitos; os não editados não são relidos (contador de leituras) | Must | D-5 |
| FR-8 | Um PDF que sumiu do caminho e cujo conteúdo aparece em outro caminho é reconhecido como movido ou renomeado: o registro segue (mesmo `uid`). Só se calcula o hash dos candidatos de mesmo tamanho cujo registro tem hash; sem hash conhecido, um candidato de mesmo tamanho e mesma data de modificação também conta. | D-5 | Mover e renomear um arquivo e reescanear mantém uid e progresso; arquivo diferente de mesmo tamanho não é confundido | Must | D-5 |
| FR-9 | Um livro cujo arquivo sumiu com a pasta acessível fica "Arquivo não encontrado": esmaecido, com o progresso guardado, e volta ao normal se o arquivo voltar (no mesmo caminho ou movido). "Remover do catálogo" é a única ação que apaga o registro (marca `deleted_at`) e nunca toca no arquivo; um arquivo que ainda exista reaparece, sem progresso, na varredura seguinte. | D-4b | Sumir, reescanear, voltar e reescanear: mesmo registro; remover marca e esquece o progresso | Must | D-4b |
| FR-10 | Se a pasta do acervo não está acessível (disco desmontado), a tela mostra o catálogo esmaecido com o aviso, "Reescanear" fica desativado e nada é marcado como não encontrado; "Tentar de novo" confere de novo. | D-4b | Com a pasta ausente, nenhum registro muda; ao voltar, o catálogo volta ao normal | Must | D-4b |
| FR-11 | Um PDF substituído por outro livro no mesmo caminho conta como editado (FR-7). O menu do cartão tem "Zerar progresso…" (página 1, modo padrão), com confirmação. | D-5 | Zerar volta o livro à página 1 e ao zoom e modo padrão | Must | D-5 |
| FR-12 | Duplicados (mesmo conteúdo em dois caminhos) são dois livros, cada um com o seu progresso. PDF protegido por senha ou corrompido é um livro com capa genérica, nome do arquivo (ou do Calibre) e a etiqueta "Protegido por senha" ou "Não foi possível abrir"; a varredura segue com os demais; abrir mostra a mensagem. Não se pede senha. | D-10 | Um PDF corrompido e um cifrado de teste não interrompem a varredura e mostram a etiqueta | Must | D-10 |
| FR-13 | A tela busca por nome (as palavras da busca, sem diferenciar maiúsculas e acentos, mesmo controle da tela Workspaces) e ordena por Nome A–Z (padrão), "Aberto por último" ou "Mais recentes na pasta" (data de modificação do arquivo). A ordem escolhida fica no aparelho. | D-4 | Tabela de casos de busca e das três ordens; livros nunca abertos vão ao fim em "Aberto por último" | Must | D-4 |
| FR-14 | Abrir um livro (clique no cartão, ou "Abrir" / "Abrir em janela" do menu) usa o leitor existente: painel de páginas e índice, busca, modos de rolagem, zoom, atalhos vim, seleção de texto, dica "?". Abre no app com "Voltar" ao Acervo e em janela à parte (uma por livro). A seleção só oferece "Copiar": sem criar card, gerar, recortar ou anexar. Abrir calcula o hash do conteúdo, se faltar. | D-9, D-11 | Tela e janela leem o mesmo livro; a barra de seleção só tem Copiar; teste de interface | Must | D-9, D-11 |
| FR-15 | A última página, o zoom e o modo de rolagem (por página ou contínuo) ficam lembrados por livro, e voltam ao reabrir o livro, em qualquer workspace e depois de um reescaneamento. O modo de rolagem global do app não muda ao ler um livro. A gravação só ocorre se o app pode gravar. | D-5 | Reabrir devolve página, zoom e modo; o modo global dos materiais não muda; em modo só leitura nada é gravado | Must | pedido do dono |
| FR-16 | O livro abre por abertura direta do arquivo, sem carregar o PDF inteiro na memória, e o limite de 200 MB de importação não vale para o Acervo. O leitor reconhece arquivo trocado ou editado durante a leitura (cache de documento por caminho, tamanho e data) e solta o arquivo ao fechar o leitor. | pedido do dono | Teste de memória num JVM filho com pouca memória abrindo um PDF sintético grande; um PDF de 285 MB real abre e desenha a página 1 (medição manual) | Must | pedido do dono |
| FR-17 | O Acervo só lê a pasta: nenhum arquivo é criado, alterado, renomeado ou apagado nela, e nada dos livros é indexado. | pedido do dono | Teste compara a árvore antes e depois da varredura e da leitura | Must | pedido do dono |
| FR-18 | O formato do `acervo.db` é pronto para sincronizar, como o das coleções: `uid` global em toda linha que viaja, apagar marca `deleted_at` (gatilho recusa `DELETE`), `change` e `writer` por gatilhos; o que é só do aparelho (caminho absoluto, tamanho, data, hash conferido, cache, achado/ausente) fica em tabela à parte, classificada como local. Nenhuma coluna fica sem classificação. Não há troca nesta intent. | pedido do dono | Teste de classificação de colunas e de gatilhos | Must | pedido do dono |
| FR-19 | O banco só é criado na primeira gravação; um banco de versão mais nova é recusado sem alteração e um mais antigo é atualizado com cópia antes, só quando a gravação está liberada. Quando outro aparelho está escrevendo (modo só leitura), a tela mostra o catálogo e desativa Reescanear, Remover e Zerar progresso. | M-41, M-45 | Migração de banco com teste; modo só leitura | Must | M-45 |
| FR-20 | A leitura do livro não conta como tempo de estudo de nenhum workspace, e o app não grava nada em workspace nenhum ao ler um livro. | escopo | Teste: ler um livro não altera nenhum `workspace.db` | Must | escopo |
| FR-21 | A tela é usada só no desktop nesta entrega: no Android o menu e o botão não aparecem. | escopo | Teste de interface com a plataforma sem acervo | Must | escopo |

### Non-functional
| ID | Requirement | Verification |
|---|---|---|
| NFR-1 | **Memória:** abrir, desenhar e ler um PDF de centenas de MB usa memória pequena e independente do tamanho do arquivo. | Teste com JVM filho de memória limitada e PDF sintético de 256 MB; medição do PDF real |
| NFR-2 | **Varredura barata:** reescanear um catálogo já conhecido só lê diretórios e metadados de arquivo (tamanho e data); só o que mudou é relido. 5 000 PDFs fictícios em menos de poucos segundos e sem ler arquivo. | Teste de contagem de leituras e de tempo |
| NFR-3 | **Interface viva:** capas e hashes são feitos fora da tela principal, um de cada vez; a lista de nomes aparece antes das capas. | Teste de interface com as capas atrasadas |
| NFR-4 | **Segurança dos dados:** o catálogo nunca apaga progresso por engano (pasta fora do ar, disco desmontado, varredura cancelada ou interrompida). | Testes de cada caso; M-45 não se aplica porque nada é substituído, só marcado |
| NFR-5 | **Estilo:** guia de estilo, controles de `ui/controls`, tema Dracula e Alucard, botão para toda ação de teclado (M-22/M-35); `check-ui-style` verde. | `scripts/check-ui-style.sh` |
| NFR-6 | **Privacidade:** o app não abre porta nem envia o catálogo; `acervo.db` não entra no snapshot nem na troca (M-38). | Teste: a troca de workspaces e a de coleções não leem o `acervo.db` |
| NFR-7 | **Testes limpos:** pastas e PDFs temporários são apagados (M-43) e dados reais do dono não entram em testes nem no repositório (M-21). | `scratchFolder` e revisão |
| NFR-8 | **Compatibilidade:** no Windows o arquivo aberto trava a edição e a troca; por isso o leitor solta o arquivo ao fechar e um arquivo trocado é relido pela chave caminho+tamanho+data. | Teste do cache de documentos com arquivo reescrito |

### Assumptions & open questions

- A-1 O hash do conteúdo é SHA-256 em fluxo (sem carregar o arquivo), calculado ao abrir e para candidatos a movido, nunca na varredura de um arquivo que não mudou.
- A-2 O reescaneamento não percorre pastas ocultas nem entra em atalhos de pasta que saiam da pasta do acervo.
- A-3 Backup e exportação do `acervo.db` (progresso) ficam fora desta fase; o catálogo se refaz pela varredura, mas o progresso não. Vira item do backlog (BL-62).
- A-4 Sem coleção de acervo, tags ou favoritos nesta fase.
- A-5 O caminho relativo usa `/` no banco nas duas plataformas.
