# Requisitos — sync-files (BL-42, parte 4)

## Original request

Abrir a quarta intent da sincronização contínua (BL-42): levar entre os aparelhos pareados os arquivos originais dos
materiais (PDFs e outros arquivos guardados na pasta do workspace), que hoje não viajam — só os dados viajam
(protocolo 4: todos os workspaces com todos os aparelhos pareados, troca ao vivo, log de mudanças, gravação mais
recente vence e apagado por marca). Motivo: ler os materiais num tablet Android. Ordem decidida pelo dono: (1) esta
intent; (2) leitor de PDF no Android; (3) Acervo no Android com "baixar neste aparelho"; (4) caneta. O desenho deve
servir de base para a transferência de arquivos do passo 3 (livros do Acervo, sob demanda, centenas de MB), sem
implementar o Acervo agora. Pontos a decidir com o dono: envio automático ou sob demanda; limite de tamanho e falta de
espaço; transferência em partes com retomada e verificação por hash; rede; progresso visível; material apagado ou
arquivo editado; compatibilidade de protocolo. [reescrito, M-19] [src: .aidlc/backlog.md BL-42]

## 1.1 Intent & stakeholders

**Problema.** A troca leva as linhas de `material` (com `stored_path`, o caminho do original na pasta do workspace),
mas não o arquivo: no outro aparelho o material aparece, mas o PDF não existe e não abre. As imagens dos cards já
viajam por hash, inteiras e sem retomada. [src: docs/sync-protocol.md §1 e §7; core/.../sync/ExchangeTarget.kt]

**Intenção.** Fazer o original de cada material chegar sozinho aos aparelhos pareados, com retomada, verificação e
progresso visível, e deixar a transferência de arquivo pronta para ser usada sob demanda pelo Acervo (passo 3).

| Papel      | Quem                                                                    |
|------------|-------------------------------------------------------------------------|
| Decide     | O dono do projeto                                                       |
| Afetado    | Quem estuda com o MIND num PC e num tablet Android                      |
| Consultado | As intents 261204, 261205 e 261206 (sync) e 261207-book-library (Acervo) |

| ID   | Sinal de sucesso                                                                                          |
|------|-----------------------------------------------------------------------------------------------------------|
| SM-1 | Um PDF importado num aparelho abre no outro sem nenhuma ação, depois da troca e do download               |
| SM-2 | Uma queda no meio do download retoma de onde parou e o arquivo final confere com o hash                    |
| SM-3 | O tablet nunca fica com menos de 1 GB livre por causa dos originais; o que não coube aparece como tal     |
| SM-4 | A pessoa vê o que falta baixar (Dispositivos) e o estado de cada material (Biblioteca)                     |
| SM-5 | A transferência é genérica o bastante para o Acervo baixar um livro sob demanda sem outro protocolo       |

### Decisões do dono

| ID   | Decisão |
|------|---------|
| D-1  | Rota custom igual à das intents de sync: 1.1, 1.4, 1.6, 2.1 (reuso), 2.3, 2.5, 2.6, 2.7, 2.9, 3.5, 3.6; sem Operations (2026-12-08) |
| D-2  | Originais vêm automaticamente, em segundo plano, depois da troca de dados, um por vez; abrir um material ainda não baixado o põe no início da fila (2026-12-08) |
| D-3  | Reserva de 1 GB livre e limite de 200 MB por arquivo para vir sozinho; acima do limite, só pelo botão "Baixar neste aparelho" (2026-12-08) |
| D-4  | Transferência em partes, com retomada a partir de um byte e verificação SHA-256; hash e tamanho do original viajam com a linha do material (2026-12-08) |
| D-5  | Progresso na tela de Dispositivos (resumo e arquivo atual) e na Biblioteca (estado por material: na fila, baixando, acima do limite, sem espaço, falhou) (2026-12-08) |
| D-6  | Material apagado em outro aparelho: o original é apagado ao receber a exclusão, como a exclusão local; um download dele em curso é cancelado (2026-12-08) |
| D-7  | O original é identificado pelo hash: uma versão da linha com hash diferente traz o arquivo novo, que substitui o antigo de uma vez; protocolo 5, sem falar com o 4 (os dois aparelhos atualizam) (2026-12-08) |
| D-8  | Com três ou mais aparelhos, baixa de qualquer pareado visível que tenha o arquivo, retomando o mesmo `.part` (2026-12-08) |
| D-9  | "Remover deste aparelho" (liberar espaço) fica para o backlog, junto com o Acervo no Android (2026-12-08) |
| D-10 | Downloads só com o app aberto e a sincronização ligada; param com Pausar; sem serviço em segundo plano nem permissão nova no Android (2026-12-08) |
| D-11 | Prova na suíte (dois e três aparelhos simulados), entre dois processos no PC e no AVD `tablet` com dados fictícios; nunca o tablet real (2026-12-08) |

### Assumptions & open questions

- ASSUMPTION A-1: no Android a pasta de dados é um caminho comum na área privada do app (`filesDir/mind`, campo de
  texto na tela de pasta), lido com `java.io.File` pelo mesmo código do desktop; não há SAF nem `content://` nos
  originais. O seletor de documentos só aparece ao importar um arquivo ou um backup. [src: androidApp/.../MainActivity.kt, ui/.../MindApp.kt FolderScreen]

## 1.4 Scope

| Dentro | Fora |
|---|---|
| Hash SHA-256 e tamanho do original em cada material, calculados uma vez para os que já existem | Acervo no Android, catálogo de livros na troca (BL-63) |
| Fila de downloads em segundo plano depois da troca, um por vez, com prioridade ao abrir | Leitor de PDF no Android (próxima intent) |
| Download em partes, retomada a partir de um byte, `.part` na pasta do workspace, hash conferido antes do nome final | "Remover deste aparelho" e estado "não baixar" (D-9, backlog) |
| Reserva de 1 GB e limite de 200 MB; botão "Baixar neste aparelho" acima do limite | Download em segundo plano no Android, notificações, permissões novas |
| Qualquer pareado visível que tenha o arquivo serve (três aparelhos) | Rede fora da LAN, nuvem |
| Exclusão do material apaga o original nos outros; hash novo substitui o arquivo | Fusão de conteúdo de arquivos; edição de originais no app |
| Progresso em Dispositivos e estado por material na Biblioteca; abrir material sem original mostra o estado | Mudar como as imagens dos cards viajam (seguem inteiras por hash) |
| Protocolo 5 (rotas de arquivo com início, consulta de quem tem), contrato e vetores | Compatibilidade com o protocolo 4 |
| Transferência genérica (escopo e hash), pronta para o Acervo usar sob demanda | |
| Prova: suíte com dois e três aparelhos, dois processos no PC, AVD `tablet` | |

### Assumptions & open questions

- ASSUMPTION A-2: o limite de 200 MB coincide com o limite de importação atual (`DEFAULT_MAX_UPLOAD_MB`), então hoje
  quase nenhum material passa dele; o botão "Baixar neste aparelho" existe para os casos acima e para o Acervo.
  [src: core/.../ingestion/MaterialImportService.kt]
- ASSUMPTION A-3: materiais de texto colado e páginas da web também têm original na pasta (`.md`, `.txt`, `.html`) e
  viajam do mesmo jeito. [src: MaterialImportService.kt]

## 2.1 Reverse engineering

Reuso da `.aidlc/codekb/MIND/` e das intents 261204 a 261206 e BL-68. Fatos conferidos no código de `7d6a8b1`:

- O original de um material fica em `files/<uuid>/<nome>` dentro da pasta do workspace (`MaterialImportService`); a linha guarda o caminho relativo em `stored_path`, que já viaja. Nada no app altera o original depois de importado. A importação lê o arquivo inteiro na memória, limitada a 200 MB (`DEFAULT_MAX_UPLOAD_MB`).
- `containedFile` só devolve o caminho se o arquivo existir e estiver dentro de `files/`; o leitor responde `FILE_MISSING` ("O arquivo original não foi encontrado.") quando não existe.
- Apagar um material na tela remove a pasta do original (`deleteMaterialFolder`); a exclusão vinda de outro aparelho hoje só marca a linha.
- As imagens dos cards já viajam: `GET /v1/workspaces/{syncId}/files/{hash}`, baixadas inteiras para um arquivo temporário, conferidas pelo hash e guardadas em `files/images/<hash>.<ext>` (`WorkspaceTarget.fetch`, `FileSnapshotStore`). Não há retomada nem `Range` no transporte HTTP próprio (`HttpWire`).
- `Merged.Whole.applied` diz, por linha aplicada, a mudança e o efeito (`CREATED`, `CHANGED`, `DELETED`): é onde a exclusão e a troca de hash de um material aparecem depois da troca.
- `SyncEngine` tem a pausa (`SyncState.paused`), o estado ao vivo, os pares vistos (`seen`) e o fluxo `status`; `SyncRunner` troca com um par por vez sob o `gate`.
- No Android a pasta de dados é `filesDir/mind` (área privada), com `java.io.File` pelo mesmo `FileSnapshotStore` do desktop (A-1).

## 2.3 Requirements

### Funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| FR-1  | Cada material guarda o SHA-256 e o tamanho do seu original (`file_sha256`, `file_size`), que viajam com a linha. A importação os grava; os materiais que já existem os recebem uma vez, no aparelho que tem o arquivo, como mudança comum | D-4, D-7 |
| FR-2  | Depois de cada troca de um workspace (incremental ou primeira cópia) e ao ligar a sincronização, o aparelho põe na fila os originais que faltam: material vivo, com hash, cujo arquivo não existe em `stored_path` ou tem outro tamanho | D-2 |
| FR-3  | A fila baixa um arquivo por vez, em segundo plano, sem segurar a troca de dados; abrir um material ainda não baixado o põe no início da fila | D-2 |
| FR-4  | O download vai para `<hash>.part` numa pasta de chegada dentro do workspace; se cair, a próxima tentativa pede a partir do byte que já chegou, do mesmo ou de outro aparelho; no fim o hash é conferido e só então o arquivo assume o caminho final, de uma vez. Hash diferente descarta o `.part` e marca falha | D-4, SM-2 |
| FR-5  | Antes de cada arquivo, se o que falta baixar deixaria menos de 1 GB livre, ele não é baixado e fica "sem espaço"; tenta de novo na próxima troca ou pelo botão | D-3, SM-3 |
| FR-6  | Arquivos acima de 200 MB não entram sozinhos na fila; ficam "não baixado" com "Baixar neste aparelho", que os põe na fila (a reserva de 1 GB continua valendo) | D-3 |
| FR-7  | O arquivo é pedido ao aparelho da troca; se ele não tiver (`FILE_MISSING`) ou cair, aos outros pareados visíveis; sem nenhum, fica "esperando um aparelho com o arquivo" e volta quando um aparecer | D-8 |
| FR-8  | Exclusão de material que chega de outro aparelho apaga a pasta do original depois de aplicada a troca, e cancela o download dele; o caminho só é apagado se tiver a forma `files/<pasta>/<nome>` dentro do workspace | D-6 |
| FR-9  | Uma versão da linha que traz outro hash põe o novo original na fila; o arquivo novo substitui o antigo de uma vez, só depois de conferido | D-7 |
| FR-10 | Downloads só com a sincronização ligada e não pausada, com o app aberto; Pausar e desligar param o arquivo atual (o `.part` fica para retomar); esquecer um aparelho tira-o das fontes | D-10, M-38 |
| FR-11 | Dispositivos mostra o painel "Arquivos dos materiais": estado (baixando, em dia, sem espaço, pausado), arquivo atual com aparelho e bytes, total da fila em arquivos e MB, próximos da fila e os que ficaram acima do limite | D-5, mockup |
| FR-12 | A Biblioteca mostra por material o estado do original neste aparelho (neste aparelho, na fila, baixando com %, não baixado acima do limite, sem espaço, falhou com motivo, esperando aparelho) com "Baixar neste aparelho" e "Tentar de novo"; "Ler" sem original abre um aviso com o estado e prioriza o material | D-5, mockup |
| FR-13 | Protocolo 5: o pedido de arquivo de um workspace aceita o byte inicial (`from`), serve imagens e originais pelo hash e responde `FILE_MISSING` quando não tem; `hello` diz 5 e um aparelho com o 4 é recusado com "Atualize o MIND nos dois". Contrato e vetores atualizados | D-7, M-41 |
| FR-14 | A transferência é genérica: um arquivo é pedido por escopo e hash, com tamanho e início, e a fila aceita trabalhos automáticos e sob demanda, para o Acervo usar depois sem outro protocolo | SM-5 |
| FR-15 | O caminho que chega na linha (`stored_path`) só é escrito se tiver a forma `files/<pasta>/<nome>` sem `..` nem caminho absoluto; outro é recusado e o material fica "falhou" | M-38 |

### Não funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| NFR-1 | Um PDF de 200 MB passa entre dois processos no PC, na mesma máquina, em até 60 s, com memória limitada (pedaços de 64 KB, nunca o arquivo inteiro na memória) | SM-1 |
| NFR-2 | O cálculo de hash dos materiais existentes não trava a tela nem a troca e lê cada arquivo uma só vez | FR-1 |
| NFR-3 | Retomada provada com queda simulada em vários pontos, com dois e três aparelhos, e hash errado provado; sequências de semente fixa na suíte | [mem: M-42], SM-2 |
| NFR-4 | Nenhuma porta, permissão ou dependência nova; só pareados, TLS fixado | [mem: M-37, M-38] |
| NFR-5 | As leituras de material com as colunas novas comparadas com o código anterior no workspace grande fictício: no máximo 20% (ou 50 ms) mais lentas | [mem: M-44] |
| NFR-6 | Provas só com dados fictícios em pastas temporárias apagadas no fim; fixtures congeladas intocadas | [mem: M-21, M-39, M-43] |
| NFR-7 | As telas seguem o guia de estilo e os dois temas; Linux, Windows e Android compilam e passam no CI; prova no AVD `tablet` | [mem: M-35, M-36], D-11 |

### Rastreio

| Sinal | Requisitos |
|---|---|
| SM-1 | FR-1 a FR-3, FR-7, FR-9, NFR-1 |
| SM-2 | FR-4, NFR-3 |
| SM-3 | FR-5, FR-6 |
| SM-4 | FR-11, FR-12 |
| SM-5 | FR-13, FR-14 |

FR-8, FR-10 e FR-15 vêm de D-6, D-10 e da M-38.

### Assumptions & open questions

- ASSUMPTION A-4: o formato do `workspace.db` muda (migração com as duas colunas); como a M-41 permite, não há
  compatibilidade com aparelhos na versão anterior: os dois atualizam. [M-41, D-7]
- ASSUMPTION A-5: o estado de cada download (fila, falha, sem espaço) vive na memória do processo; ao reabrir o app,
  a fila é refeita olhando os arquivos e os `.part`. Nada novo é gravado em banco para isso. [FR-2]
- ASSUMPTION A-6: as imagens dos cards continuam no caminho de hoje (inteiras, sem retomada), só passando pela rota
  que agora aceita `from`. [escopo]
