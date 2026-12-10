# Requisitos — acervo-android (BL-63, BL-74)

## Original request

(Reescrito, M-19.) Passo 3 da ordem aprovada pelo dono: o Acervo no Android com cópia de livros entre aparelhos. No
tablet aparece o catálogo do Acervo (capa e nome); a pessoa pede uma cópia de um livro para ler no aparelho (do PC para
o tablet e o contrário), lê com o leitor existente, o progresso de cada livro sincroniza, e dá para remover a cópia de
um aparelho sem apagar o livro do catálogo. Reutilizar a transferência de arquivos dos originais (livros de centenas de
MB). Só PDF, sem indexação, sem depender do Calibre. A caneta (BL-19) fica fora.

## 1.1 Intent & stakeholders

Quem estuda com o MIND num PC e num tablet Android quer ver no tablet o mesmo Acervo do PC e ler um livro lá sem
cabo nem cópia manual. Decide: o dono do projeto.

## 1.4 Scope

Dentro: catálogo do Acervo sincronizado (com capas e progresso), tela do Acervo no Android, pedido de cópia nos dois
sentidos pela fila de transferência, "Adicionar PDF" no Android, remover a cópia de um aparelho, remover do catálogo.
Fora: caneta e anotações (BL-19), EPUB e outros formatos, indexação, OCR no Android (BL-77), pasta escolhida no Android,
download com o app fechado (BL-80), backup do `acervo.db` (BL-62), Calibre como requisito.

### Decisões do dono

| ID | Decisão |
|---|---|
| D-1 | No Android os livros ficam na pasta privada do app |
| D-2 | Um livro do tablet entra pelo botão "Adicionar PDF" (cópia para a pasta de livros) |
| D-3 | No PC o livro vindo de outro aparelho é gravado em `<pasta do Acervo>/MIND/`; o app só cria arquivos novos ali |
| D-4 | O catálogo inteiro sincroniza sozinho, com capas, progresso e em quais aparelhos há o arquivo; PDFs só sob pedido |
| D-5 | O pedido fica guardado até o aparelho que tem o livro aparecer, mesmo reabrindo o app; pode cancelar |
| D-6 | Sem limite de 200 MB para livro pedido; reserva de 1 GB livre |
| D-7 | "Remover do catálogo" vale em todos e apaga as cópias guardadas pelo app (aviso se for a única); arquivos da pessoa nunca são apagados |
| D-8 | No Android a tela fica acesa enquanto um livro pedido baixa |

Mockup aprovado em 2026-12-09: `mockups/acervo-android.html`.

## 2.1 Reverse engineering

Reuso da codekb e das intents 261207 (Acervo), 261208 (originais) e 261209-android-reader. Conferido em `16d03aa`:

- `acervo.db` já tem `uid`, apagado por marca, `change`, `writer` e gatilhos; faltam as tabelas `sync_*`.
- Planejamento e coleções são trocados como bancos acima dos workspaces (`SharedDatabases`); o Acervo entra igual.
- `book.rel_path` viaja e a varredura casa todos os livros vivos por ele: com vários aparelhos o caminho local precisa
  ficar em `book_file`, e um livro sem arquivo aqui não pode virar "não encontrado".
- O PC só calcula o SHA-256 de um livro ao abri-lo; para outro aparelho pedir e conferir, hash e tamanho precisam viajar.
- `FileTransfers` é genérica (retomada, hash, reserva); `ask` já ignora o limite de 200 MB.
- `DesktopBookFiles` usa só `java.io`/`nio` e pode ir para `jvmShared` (minSdk 30).

## 2.3 Requirements

### Funcionais

| ID | Requisito | Origem |
|---|---|---|
| FR-1 | Com a sincronização ligada, o catálogo (nome, autor, nome dado, oculto, tamanho, páginas, hash, capa, progresso, zoom, modo, apagado) vai a todos os aparelhos pareados, nos dois sentidos | D-4 |
| FR-2 | As capas que faltam num aparelho são buscadas depois da troca, sem entrar na fila dos arquivos grandes | D-4 |
| FR-3 | O catálogo guarda em quais aparelhos há o arquivo de cada livro; o cartão diz "Neste aparelho", "No <nome>" ou "Nenhum aparelho tem o arquivo" | D-4 |
| FR-4 | O PC calcula em segundo plano, um livro por vez e uma vez só, o hash, o tamanho e a capa dos livros que ainda não os têm | FR-1 |
| FR-5 | "Baixar neste aparelho" guarda o pedido (local), mostra fila, progresso, "Esperando um aparelho", "Sem espaço" e "Falhou", e permite cancelar | D-5, D-6 |
| FR-6 | O download retoma de onde parou, confere o SHA-256 antes de aparecer e não deixa menos de 1 GB livre | D-6 |
| FR-7 | No Android o arquivo fica na pasta de livros do app; no PC em `<pasta>/MIND/`, com nome que não sobrescreve nada; sem pasta escolhida o PC pede a pasta antes | D-1, D-3 |
| FR-8 | "Adicionar PDF" (Android) copia o arquivo em partes para a pasta de livros e o cataloga; conteúdo já catalogado não duplica | D-2 |
| FR-9 | O mesmo conteúdo achado em dois aparelhos vira um livro só, com o progresso mais recente | mockup |
| FR-10 | "Remover deste aparelho" existe só para cópias guardadas pelo app; o livro e o progresso ficam; sendo a única cópia, o aviso diz isso | D-7, mockup |
| FR-11 | "Remover do catálogo" propaga e apaga as cópias guardadas pelo app em cada aparelho; um arquivo da pessoa, ou uma cópia que ela alterou, fica | D-7 |
| FR-12 | Um livro alterado no aparelho de origem é baixado de novo onde havia cópia do app; a antiga vale até a nova conferir | coerência com os materiais |
| FR-13 | O leitor existente abre o livro no Android; página, zoom e modo valem por livro e sincronizam; a leitura mais recente vale; o livro aberto não pula | objetivo |
| FR-14 | O Android tem a entrada Acervo no menu e o botão na tela Workspaces, "Mostrar: Todos / Neste aparelho", busca e ordem | mockup |
| FR-15 | Enquanto um livro pedido baixa, a tela do Android fica acesa | D-8 |
| FR-16 | Protocolo 6: o Acervo é o banco compartilhado `acervo`, e `files/{hash}` serve livro (com `from`) e capa; um aparelho com o protocolo 5 é recusado com "Atualize o MIND nos dois" | M-41 |
| FR-17 | O painel de arquivos em Dispositivos lista também os livros | mockup |

### Não funcionais

| ID | Requisito | Origem |
|---|---|---|
| NFR-1 | Um livro de 285 MB é copiado, transferido, conferido e aberto sem o arquivo inteiro na memória | objetivo |
| NFR-2 | Nenhuma permissão, porta ou dependência nova | M-37, M-38 |
| NFR-3 | Só se escreve na pasta da pessoa dentro de `MIND/`; só se apaga arquivo que o app criou e que não mudou desde então | D-3, D-7 |
| NFR-4 | Um `acervo.db` existente é migrado com cópia antes, sem perder nomes, ocultos nem progresso | M-45 |
| NFR-5 | Fusão do Acervo provada com sequências aleatórias de semente fixa; leituras comparadas num catálogo grande fictício | M-42, M-44 |
| NFR-6 | Testes só com dados fictícios em pastas temporárias apagadas; AVD `tablet`; nunca o tablet nem as pastas reais | M-21, M-43 |

### Assumptions & open questions

- A-1 A primeira execução depois de atualizar lê a pasta do Acervo inteira uma vez (hashes), em segundo plano.
- A-2 Um aparelho sem sincronização ligada continua com o Acervo como hoje; nada é calculado à toa.
