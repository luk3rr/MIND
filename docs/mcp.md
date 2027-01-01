# Servidor MCP (para IAs)

O MIND no desktop pode abrir um servidor [MCP](https://modelcontextprotocol.io) para que uma IA de sua confiança
(Claude, ou qualquer cliente MCP) consulte e altere os seus estudos. Não há chat dentro do app. O servidor é só do
desktop (Linux e Windows); o Android não tem.

## Como ligar

1. Abra o MIND, uma pasta de dados e vá em **Configurações → Servidor MCP (para IAs)**.
2. Ligue o servidor. O app mostra o **endereço** (`http://127.0.0.1:47654/mcp`) e o **token**.
3. Configure o cliente de IA com o endereço e o cabeçalho `Authorization: Bearer <token>`.

Por exemplo, no Claude Code:

```sh
claude mcp add --transport http mind http://127.0.0.1:47654/mcp --header "Authorization: Bearer <token>"
```

O servidor só funciona **com o app aberto** e uma pasta de dados aberta. Ele começa desligado e a escolha fica neste
computador (nunca sincroniza).

## Segurança

- Escuta só em `127.0.0.1`; nada é anunciado na rede.
- Exige o token em todo pedido; recusa pedidos com `Origin` (página da web) e com `Host` que não seja o do próprio
  computador. **Gerar outro token** corta quem tinha o antigo.
- **Somente leitura** (opção na tela): as ferramentas que alteram dados somem da lista e são recusadas.
- O **registro das chamadas** (hora, ferramenta, workspace e resultado, sem o conteúdo nem o token) aparece na tela e
  fica em `mind-mcp.log`, ao lado das configurações do app (`mind-mcp.properties`, com permissão só do seu usuário).
- A lista de ferramentas é fechada. Nenhuma ferramenta apaga dados de verdade (arquivar só marca), sincroniza, faz ou restaura backup, gera itens com
  o modelo (gasta dinheiro), grava arquivos fora do app nem lê a chave do provedor.
- **Importação de arquivos:** `import_material_file` e `import_materials_dir` leem o arquivo **no caminho informado,
  em qualquer lugar do computador** que o seu usuário consiga abrir (decisão do dono). Só PDF, Word, Markdown ou texto,
  até 200 MB; um atalho vale pelo arquivo para o qual aponta. O conteúdo importado fica legível pela IA
  (`material_chunks`), então quem tem o token, ou uma IA induzida por um texto malicioso, alcança qualquer documento
  desses tipos. **Somente leitura** desliga a importação.

## Ferramentas

Toda ferramenta de workspace recebe o `workspaceId` (veja `list_workspaces`). As do **Plano** não têm workspace: o
planejamento é um só, acima dos workspaces. O que a IA muda aparece na janela do app na hora, também no quadro do Plano.
Nenhuma ferramenta apaga de verdade: "arquivar" só marca, e o que foi marcado continua no banco.

### Controles de toda escrita

Toda ferramenta que escreve aceita dois argumentos a mais:

- `dryRun: true`: confere a chamada com as regras reais e diz o que mudaria (`{"dryRun":true,"wouldReturn":...}`), sem
  gravar nada e sem avisar a janela. Os uids que aparecem em coisas novas não são guardados.
- `idempotencyKey`: um texto de 1 a 128 caracteres, à escolha de quem chama. Repetir a mesma chamada com a mesma chave em
  até 10 minutos devolve a primeira resposta (com `_meta.replayed: true`) sem gravar de novo; a mesma chave com outra
  chamada é erro. A memória das chaves fica no app e zera ao reiniciar.

As escritas devolvem o objeto criado ou alterado (uid, coluna, posição) e os erros dizem o campo e o motivo, por exemplo
`VALIDATION_ERROR: Unknown marker 'Nada'. Markers: Teoria, Questões.`

### IDs dos cards

Um quadro com **prefixo** (definido no cabeçalho do quadro ou com `set_plan_subject_prefix`) dá a cada card um ID como
`PORT-12`. As respostas trazem `id` (nulo enquanto o quadro não tem prefixo), e onde se pede o uid de uma tarefa
(`taskUid`, `parentUid`, `afterTaskUid`, `beforeTaskUid`, `taskUids`) o ID também serve, em maiúsculas ou minúsculas.
Um número não se repete no quadro. Trocar o prefixo muda todos os IDs do quadro e o antigo fica livre. Um card movido
para outro quadro ganha um ID novo, e o antigo continua achando o card. Um card restaurado volta com o mesmo número.
Dois aparelhos sem contato podem dar o mesmo número: na sincronização o card criado primeiro fica com ele.

### Servidor

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `server_info` | nenhum | Versão do app e dos bancos (`schemas`), protocolo, `readOnly`, `writeToolsEnabled` e as listas `tools` e `writeTools` do que está ligado agora |

As listas ordenadas por nome (workspaces, tópicos, etiquetas) saem em ordem natural: "2." antes de "10.", números
antes de letras, sem diferenciar maiúsculas nem acentos.

### Importar arquivos deste computador

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `import_material_file` | `workspaceId`, `path`; opcionais `title`, `tags` | Importa o arquivo; devolve `{"material": ..., "duplicate": false}` |
| `import_materials_dir` | `workspaceId`, `dir`; opcionais `tags`, `recursive` (padrão false) | Importa os arquivos da pasta; devolve `materials`, `duplicates` e `errors` (`file`, `reason`) |

- A leitura do material segue em segundo plano: acompanhe o `status` em `list_materials`.
- **Duplicata** é o mesmo conteúdo (SHA-256) de um material ativo do workspace. Não entra de novo, a resposta aponta o
  material que existe (`duplicate: true` ou `duplicates[].materialId`) e as etiquetas dele não mudam. Dois arquivos
  iguais na mesma chamada entram uma vez (`sameContentAs`).
- O caminho tem de ser absoluto. Peça à IA só os arquivos que você quer no app.
- `import_materials_dir` importa em ordem natural de caminho, aceita no máximo 100 arquivos por chamada, ignora arquivos e pastas ocultos, não segue atalhos
  de pasta e lista em `errors` o que não pôde entrar.
- `dryRun` diz o que entraria, o que é duplicata e o que seria recusado, sem copiar nada.

### Plano (leitura)

| Ferramenta | Argumentos | O que devolve |
|---|---|---|
| `study_plan` | nenhum | Os assuntos da fila em ordem (`order`, `uid`, `title`, `current`, `daysSinceSeen`), o `current` e o `next` |
| `list_plan_subjects` | opcional `includeArchived` | Assuntos não arquivados com `prefix`, as colunas (`uid`, `name`, `state` todo/doing/done, `taskCount`) e os nomes dos marcadores; com `includeArchived`, também `archived` (`uid`, `title`, `prefix`, `taskCount`, `archivedAt`) |
| `list_plan_tasks` | todos opcionais: `subjectUid` ou `subject` (título), `prefix` (ex.: PORT), `lane` (nome), `state`, `marker`, `tag`, `dueFrom`, `dueTo` (yyyy-mm-dd), `includeSubtasks` (padrão true), `parentUid`, `limit` (padrão 100, até 300), `offset`, `includeArchived`, `summary` | `total` e `tasks` com `uid`, `id`, `title`, `description` completa, `subject`, `lane`, `state`, `position` (1 é o topo da coluna), `markers`, `tags`, `dueDate`, `overdue`, `parentUid`, `subtasks`. Com `includeArchived`, também `archivedTotal` e `archived` (`uid`, `id`, `title`, `subject`, `lane`, `tags`, `parentUid`, `archivedAt`), filtrados por assunto, coluna, etiqueta, prefixo, mãe e `includeSubtasks` |
| `get_plan_task` | `taskUid` ou `id`; opcionais `subjectUid` ou `subject` | Uma tarefa com as `subtasks` |
| `search_link_targets` | todos opcionais: `query`, `type` (material, book, card, subject), `workspaceId` (seus materiais vêm primeiro), `limit` (padrão 30, até 100), `page` (página a citar) | `targets` com `type`, `name`, `where`, `ref` (para `add_plan_task_links`) e, em geral, `markdown` (a menção pronta para a descrição); livros e materiais PDF trazem `pages` quando conhecido e, com `page`, a página entra no `markdown` |

**Tamanho da resposta.** Uma resposta de `list_plan_tasks` nunca passa de 60000 caracteres nem sai cortada no meio: quando
não cabe tudo, vão só tarefas inteiras, com `truncated: true` e `nextOffset` (o `offset` da próxima chamada; vale também
para `archived`). Uma tarefa que não cabe nem sozinha vem sem o texto, com `descriptionOmitted: true`. `summary: true`
deixa de fora `description` e `links`. Em `get_plan_task`, se a resposta for grande demais, as subtarefas vêm sem o texto
(e, em último caso, a própria tarefa), com `descriptionOmitted`.

**Achar um card pelo ID.** `get_plan_task` recebe um só entre `taskUid` e `id`. O `id` é o mostrado no card (`ESTAT-3`), ou
só o número junto de `subject`/`subjectUid`. Um assunto informado junto tem de ser o do card; quando o nome vale para mais
de um card, o erro lista os uids.

### Plano (histórico e fluxo, só leitura)

Cada card guarda o que aconteceu com ele: criado, movido (de qual coluna para qual, também entre assuntos), alterado
(**quais** campos: título, descrição, prazo, card pai, marcadores ou etiquetas; nunca o conteúdo), arquivado e
restaurado, com data, hora e origem: `manual` (feito na tela) ou `mcp` (feito por uma IA, com `client` quando o pedido
traz `User-Agent`). Reordenar dentro da coluna e renomear coluna não contam. O histórico sincroniza entre os aparelhos.

| Ferramenta | Argumentos | O que devolve |
|---|---|---|
| `get_plan_task_history` | `taskUid` ou `id`; opcionais `subjectUid` ou `subject`, `limit`, `offset` | Um card (arquivado também): `timeInLanes` (`lane`, `state`, `seconds`, `current` na coluna atual), `createdAt`, `startedAt` (primeira vez numa coluna doing), `completedAt` (enquanto estiver em done), `leadTimeSeconds` (criação até a conclusão) e `events`, do mais novo para o mais antigo |
| `list_plan_history` | todos opcionais: `from`, `to`, `subjectUid` ou `subject`, `lane` (a de saída ou a de chegada), `origin`, `kind` (created, moved, edited, archived, restored), `limit`, `offset` | `total` e `events` de todos os cards, do mais novo para o mais antigo, com `taskUid`, `id`, `title` e `subject` |
| `list_plan_flow` | todos opcionais: `from`, `to`, `subjectUid` ou `subject`, `lane`, `state` (a coluna atual), `limit`, `offset` | `cards` com o tempo em cada coluna, conclusão e lead time; `totals` (segundos e cards por coluna), `completed` e `averageLeadTimeSeconds` |

- `from` e `to` são um dia `yyyy-mm-dd` deste computador (os dois incluídos) ou um instante ISO em UTC. Com período,
  `list_plan_flow` conta só o tempo dentro dele e só as conclusões dentro dele; `createdAt`, `startedAt` e
  `leadTimeSeconds` continuam sendo os do card.
- **Nada é estimado.** Um card que já existia antes do histórico tem `historyComplete: false`: o tempo começa a contar
  no primeiro movimento registrado, e um card que já estava concluído não tem `completedAt`.
- Um card restaurado é uma cópia: o histórico dele inclui o do arquivado (`restoredFrom`), sem contar o tempo em que
  ficou arquivado, e o arquivado não é contado de novo em `list_plan_flow`.
- As respostas não passam de 60000 caracteres: vão só entradas inteiras, com `truncated: true` e `nextOffset`. `limit`
  é 100 por padrão, até 300.

### Plano (escrita)

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `reorder_plan_subjects` | `subjectUids` | Os assuntos listados tomam, na ordem dada, os lugares que já ocupavam na fila; os outros não se mexem e o atual continua o mesmo |
| `set_current_plan_subject` | `subjectUid` | Torna o assunto o atual, sem marcar o anterior como visto |
| `advance_plan_queue` | nenhum | Marca o atual como visto agora e passa ao próximo |
| `complete_plan_subject` | `subjectUid` | Conclui o assunto: sai da fila com tudo o que tem |
| `return_plan_subject` | `subjectUid` | Devolve o assunto concluído à fila |
| `set_plan_subject_workspace` | `subjectUid`, `workspaceId` (número ou `null`) | Liga o assunto a um workspace em uso (ou tira a ligação); devolve o assunto |
| `create_plan_subject` | `title` | Cria o assunto no fim da fila, com A fazer, Fazendo e Feito; devolve o assunto |
| `set_plan_subject_prefix` | `subjectUid`, `prefix` | Define, troca ou (`""`) remove o prefixo dos IDs do quadro |
| `rename_plan_subject` | `subjectUid`, `title` | Renomeia |
| `archive_plan_subject` | `subjectUid` | Arquiva o assunto (suas tarefas ficam com ele) |
| `restore_plan_subject` | `subjectUid` | Volta com o assunto arquivado **como cópia**, com uid novo (ver abaixo) |
| `create_plan_lane` | `title`, `state` (todo, doing, done), `subjectUid` ou `subject` | Cria uma coluna no fim do quadro |
| `create_plan_task` | `title`, `subjectUid` ou `subject`; opcionais: `lane` (nome) ou `state`, `description` (markdown, várias linhas), `dueDate`, `markers` (nomes), `tags`, `parentUid`, e um de `position` (`start`/`end`), `afterTaskUid`, `beforeTaskUid` | Cria a tarefa (padrão: primeira coluna todo, no fim) e devolve `{"task": ...}` com o uid |
| `create_plan_tasks` | `tasks` (lista de objetos com `title` e opcionais `description`, `dueDate`, `markers`, `tags`, `parentUid`, `lane`, `state`), `subjectUid` ou `subject`, `lane`/`state` para o lote e o mesmo local (`position`, `afterTaskUid`, `beforeTaskUid`) | Cria de 1 a 50 tarefas, **tudo ou nada**, na ordem dada; devolve `{"tasks": [...]}` na mesma ordem |
| `update_plan_task` | `taskUid`; opcionais `title`, `description`, `dueDate` (`""` limpa), `markers`, `tags` (listas inteiras novas) | Muda só o que foi dado |
| `add_plan_task_links` | `taskUid`, `links` (lista: `ref` de `search_link_targets`, ou `material:<workspaceId>:<materialId>`), `page` (opcional, só com um link) | Escreve cada menção no fim da descrição, uma vez só, e devolve a tarefa |
| `move_plan_task` | `taskUid`; `lane` ou `state`, e/ou `position`, `afterTaskUid` ou `beforeTaskUid`; `subjectUid` ou `subject` para levar a outro quadro | Muda de coluna (vai ao fim se não houver posição) e/ou de lugar. Em outro quadro o `uid` é o mesmo, o `id` é novo e o antigo continua achando o card; sem coluna pedida vai à de mesmo estado; as subtarefas vão junto; uma subtarefa levada sozinha deixa de ter mãe (`detachedFromParent`) |
| `reorder_plan_tasks` | `taskUids` (lista), `laneUid` (opcional, padrão a coluna da primeira) | As tarefas listadas tomam, na ordem dada, os lugares que já ocupavam; as outras da coluna não se mexem |
| `update_plan_tasks` | `taskUids` ou `filter`; `tags`, `addTags`, `removeTags`, `markers`, `addMarkers`, `removeMarkers` | Etiquetas e marcadores de vários cards, tudo ou nada; `tags`/`markers` trocam a lista inteira. Devolve `changed` e `tasks` |
| `archive_plan_tasks` | `taskUids` ou `filter` | Arquiva vários cards com as subtarefas, tudo ou nada; devolve `archivedTaskUids` |
| `list_plan_tags` | nenhum | Etiquetas dos cards e quantos cards têm cada (arquivados não contam) |
| `rename_plan_tag` | `from`, `to` | Renomeia em todos os cards, em maiúsculas; quem já tem a nova fica com uma só |
| `rename_plan_lane` | `laneUid`, `title` | Renomeia a coluna; devolve o assunto |
| `archive_plan_lane` | `laneUid`; `destinationLaneUid` (obrigatório se há cards) | O "apagar coluna" da tela: os cards vão para o destino, a última coluna fica e **não há restaurar** |
| `reorder_plan_lanes` | `laneUids` | As colunas listadas tomam, na ordem dada, os lugares que já ocupavam |
| `complete_plan_task` | `taskUid` | Leva ao fim da primeira coluna done do assunto |
| `archive_plan_task` | `taskUid` | Arquiva a tarefa e as subtarefas; devolve os uids arquivados |
| `restore_plan_task` | `taskUid` | Volta com a tarefa arquivada **como cópia** com uid novo (marcadores, etiquetas e subtarefas arquivadas vêm junto) |

**Restaurar é por cópia.** Na sincronização entre aparelhos o que foi apagado fica apagado, então limpar a marca de
apagado seria desfeito na troca seguinte. `restore_plan_*` cria uma cópia (uid novo, no fim da coluna ou da fila) e
devolve o uid novo (`restoredFrom` diz o antigo); o arquivado continua arquivado. Guarde o uid devolvido por
`archive_plan_*` se quiser restaurar depois, ou o ache com `includeArchived` nas listas.

Os marcadores (Teoria, Questões) são os do app; um nome desconhecido é erro. As colunas se escolhem pelo nome (sem
diferenciar maiúsculas) ou pelo estado.

`filter` é um objeto com os filtros de `list_plan_tasks` (ex.: `{"subject": "Português", "state": "done"}`), com pelo
menos um; cada chamada em lote pega até 200 cards. `rename_plan_tag` não muda cards arquivados.

### Menções na descrição

A descrição de um card liga materiais, livros do Acervo, cards e assuntos; no app eles aparecem como `@Nome` e abrem com
um clique. Para pôr um material num card, use `add_plan_task_links` (ou escreva o `markdown` de `search_link_targets`
dentro da `description`) em vez de citar o nome do arquivo. A menção é um link Markdown com esquema próprio, guardado por
identificador, por isso renomear ou mover não a quebra. Um livro ou material PDF pode citar uma página, numa marca logo
depois do link (`[](mind://page/12)`); no app a menção aparece como `@Nome · p. 12` e abre nela:

```text
[@Guia de crase](mind://material/<workspace>/<material>)
[@Gramática](mind://book/<uid>)[](mind://page/12)
[@Gramática](mind://book/<uid>)   [@PORT-7 Exercícios](mind://card/<uid>)   [@Português](mind://subject/<uid>)
```

Toda resposta com uma tarefa que tem menções traz a descrição com os nomes atuais e a lista `links` (`type`, `name`,
`status`: `found`, `missing` ou `unreadable`, `ref` e, quando há, `page`, `workspaceId` e `materialId`, que servem para
`material_chunks`). Para citar uma página em `add_plan_task_links`, passe `page` com um único link: página menor que 1,
além do total ou num alvo sem páginas é recusada, e o mesmo alvo em outra página é outra menção.

### Workspaces

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `list_workspaces` | `includeArchived` (opcional, padrão false) | `workspaces` (`id`, `name`, `createdAt`, `collections` com `uid` e `name`) e, com `includeArchived`, `archived` (também com `archivedAt`) |
| `create_workspace` | `name`; opcional `collection` (nome ou uid) | Cria um workspace vazio, já na coleção dada, que precisa existir; devolve o workspace |
| `rename_workspace` | `workspaceId`, `name` | Renomeia; devolve o workspace |
| `archive_workspace` | `workspaceId` | Tira o workspace das listas; devolve-o com `archivedAt` |
| `restore_workspace` | `workspaceId` | Traz o arquivado de volta, o mesmo, sem cópia |

O nome tem até 80 caracteres e é único sem diferenciar maiúsculas; o de um arquivado continua ocupado.

**Arquivar um workspace não apaga nada.** Materiais, arquivos, cards, histórico de estudo, coleções e a ligação dos
assuntos do Plano ficam como estão. Ele sai da tela Workspaces (onde aparece em "Arquivados", com "Restaurar"), das
listas do MCP e das sugestões de menção e de vínculo; as menções já escritas continuam abrindo, e as ferramentas que
recebem o `workspaceId` dele continuam funcionando.

**Nome e arquivamento sincronizam** entre os aparelhos pareados (protocolo 9; vale o gravado por último). Um workspace
que nunca foi renomeado mantém o nome que cada aparelho já tinha. Se o nome que chega já é de outro workspace daquele
aparelho, ele aparece lá como "Nome (2)".

Se as coleções não puderem ser lidas (criadas por uma versão mais nova, por exemplo), `list_workspaces` vem sem o campo
`collections` e com `collectionsUnavailable` dizendo o motivo. Se o workspace for criado e a coleção não puder ser gravada
em seguida, a resposta traz `collectionError`.

### Coleções

Grupos de workspaces: um workspace pode estar em várias ou em nenhuma. A coleção é indicada por `collectionUid` ou por
`collection` (o nome, sem diferenciar maiúsculas), um dos dois.

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `list_collections` | `includeArchived` (opcional, padrão false) | `collections` (`uid`, `name`, `workspaces` com `id`, `name`, `uid`, e `notOnThisDevice`); com `includeArchived`, os workspaces arquivados também (`archivedAt`) |
| `create_collection` | `name` | Cria uma coleção vazia; devolve `uid` e `name` |
| `rename_collection` | `collectionUid` ou `collection`; `name` (o novo) | Renomeia; devolve `uid` e `name` |
| `add_workspace_to_collection` | `collectionUid` ou `collection`; `workspaceId` | Põe o workspace na coleção, sem tirar das outras |
| `remove_workspace_from_collection` | `collectionUid` ou `collection`; `workspaceId` | Tira o workspace da coleção; o workspace continua |

`add_` e `remove_` devolvem `collection`, `workspaceId`, `inCollection` e `changed`: repetir não muda nada
(`changed: false`). A saída só marca, e pôr de novo reaproveita a mesma linha, por isso sincroniza. O nome tem até 80
caracteres e é único entre as coleções. Não há ferramenta para apagar uma coleção. `notOnThisDevice` conta os workspaces
da coleção que este aparelho não tem.

### Materiais

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `list_materials` | `workspaceId`; opcionais `limit`, `offset`, `tags`, `status`, `read` | `total` (depois do filtro), `materials` (com `readAt`) e `tags` do workspace; `tags` exige todas |
| `rename_material` | `workspaceId`, `materialId`, `title` | Renomeia; devolve o material |
| `mark_material_read` | `workspaceId`, `materialId`, `read` | Marca um PDF como lido (ou não lido); devolve o material |
| `move_material` | `workspaceId`, `materialId`, `toWorkspaceId` | Copia para o destino e **apaga da origem, sem como desfazer**; devolve `material`, `removedMaterialId` e `leftBehind` |

`move_material` leva o arquivo, o título, as etiquetas e o assunto informado; a leitura do texto é refeita no destino.
**Não leva** grifos e desenhos, a pasta em que estava na Biblioteca, tempo de estudo, cards e questões feitos a partir do material (eles continuam na origem,
sem o material) nem atualiza os links `mind://material/...` já escritos. A origem só é apagada depois de o arquivo gravado
no destino conferir com o original. É recusado para página da web, material ainda em leitura, arquivo ausente neste
computador ou destino que já tem o mesmo conteúdo. Use `dryRun` antes: `leftBehind.linkedItems` diz quantos itens ficam.

**`read` é a fonte de verdade de "lido".** É o estado que o MIND guarda: marcado sozinho quando a leitura chega à última
página de um PDF, ou à mão (no app ou com `mark_material_read`). Uma etiqueta como `LIDO` é só uma etiqueta sua: não muda
`read` e pode divergir dele (ex.: tag LIDO, `read: false`, página 127 de 129). Para saber o que foi lido, use `read`.

`readAt` é o instante (UTC) da marca. É `null` quando não está lido e nas marcas feitas antes de o app guardar a data.
`status` é o estado da importação: `queued`, `importing`, `indexed` ou `failed`; enquanto é `queued` ou `importing`,
`pageCount` vem `null` (filtre com `status: "indexed"`). `lastPage` é onde a leitura parou, não quantas páginas foram
lidas.

### Métricas de leitura

Somente leitura. O **dia de estudo** é o dia local do computador, que vira às 4h: o que se lê à 1h conta no dia anterior.
Instantes (`readAt`) vêm em UTC.

| Ferramenta | Argumentos (todos opcionais) | O que devolve |
|---|---|---|
| `reading_log` | `from`, `to` (yyyy-mm-dd) ou `days` (últimos N dias, com hoje); `workspaceId`, `materialId`, `bookUid` ou um card (`taskUid` ou `id`, com `subject`/`subjectUid`); `includeArchived`, `limit` (padrão 500, até 2000), `offset` | A série diária bruta: uma linha por dia e por material ou livro |

Cada linha de `rows` tem `day`, o documento (`workspaceId`, `workspace` e `materialId`, ou `bookUid` para um livro do
Acervo; `title`, `format`), `pages`, `firstPage`, `lastPage`, `seconds` e `minutes`. A resposta traz também `today`,
`pagesTrackedSince`, `totalPages`, `totalSeconds` e `total` (linhas), e `truncated`/`nextOffset` quando há mais.

- `pages` são as páginas **passadas lendo** naquele dia, em qualquer aparelho: conta o que ficou para trás ao avançar até
  5 páginas de uma vez, e a última ao chegar ao fim. Voltar e pular (sumário, busca) não contam. A mesma página conta uma
  vez por dia; lida de novo em outro dia, conta de novo. `firstPage` e `lastPage` são a menor e a maior do dia, e entre elas
  pode haver lacunas.
- O registro **só existe daqui em diante**: antes de `pagesTrackedSince` (o primeiro dia registrado) `pages` é `null`,
  que quer dizer desconhecido, não zero. Também é `null` em documento sem páginas (texto, web).
- Em EPUB e MOBI as páginas são as da tela, mudam com o tamanho do texto e vêm com `pagesApproximate: true`.
- `seconds` é o tempo de leitura medido pelo cronômetro naquele dia no documento. Um cronômetro manual ligado absorve a
  leitura: o tempo vai para "manual" e as páginas continuam contadas.
- Filtrar por `workspaceId` inclui os materiais dele e os livros citados pelos cards dos assuntos ligados a ele. Filtrar
  por card usa os materiais e livros que o card e as subtarefas citam, sempre o documento inteiro.

Exemplo: `{"name": "reading_log", "arguments": {"days": 7, "workspaceId": 3}}`.

### Ritmo, projeção e tempo de estudo

Somente leitura. "Hoje" é o dia de estudo atual (vira às 4h) e **entra** nas contas, mesmo ainda em andamento.

| Ferramenta | Argumentos (todos opcionais) | O que devolve |
|---|---|---|
| `reading_pace` | `targetDate`; `marker` (padrão `Teoria`; `""` para todos os cards); `workspaceId`, `materialId`, `bookUid` ou um card (`taskUid` ou `id`, com `subject`/`subjectUid`) | Ritmo de 7, 14 e 28 dias, páginas que faltam por workspace e, com data, a projeção |
| `card_progress` | Os mesmos, mais `includeDone`, `limit` (padrão 500, até 2000), `offset` | Os cards de teoria, com os documentos citados e o que falta em cada um |
| `study_time` | `from`, `to` ou `days` (padrão 28); `groupBy` (`day`, `week` padrão, `month`); `workspaceId`, `dailyGoalMinutes`, `weeklyGoalHours`, `includeArchived`, `limit`, `offset` | Tempo de estudo por período e fonte, meta e sequências |

**Páginas que faltam.** Contam o documento inteiro, só PDFs. O que já se fez é o maior entre a última posição
(menos 1) e a maior página registrada antes do fim; marcado como lido, falta 0. Um card cita o material ou livro inteiro:
a marca de página (`mind://page/N`) e intervalos escritos na descrição são ignorados. Cada documento conta uma vez nos
totais. Documento sem número de páginas (por exemplo ainda importando) aparece em `documentsWithUnknownPages` e não
entra em `remainingPages`.

**Ritmo.** Cada item de `windows` tem `days` (7, 14 ou 28), `from`, `to`, `measuredDays` (dias da janela desde
`pagesTrackedSince`), `pages`, `seconds`, `pagesPerHour`, `pagesPerDay` e `minutesPerDay`. Só entram PDFs e dias com
registro de páginas, então logo no começo há poucos dias medidos e, sem dados, os valores são `null`.

**`reading_pace`** devolve `windows`, `materials` (todos os PDFs), `theory` (os documentos dos cards ainda não
concluídos), `cards`, `cardsDone` e `workspaces` (o mesmo, um por workspace não arquivado, com os livros que os cards dele
citam). Pedindo um material, livro ou card, devolve só `windows` e `selection`. Cada grupo tem `remainingPages`,
`documents`, `documentsWithUnknownPages` e, com `targetDate` (no futuro), `projection`:

| Campo | Significado |
|---|---|
| `daysLeft` | Dias de hoje até a data-alvo (a data-alvo não conta) |
| `requiredPagesPerDay`, `requiredMinutesPerDay` | O necessário para acabar a tempo |
| `currentPagesPerDay` | Ritmo dos últimos 14 dias naquele grupo |
| `paceRatio`, `onPace` | Atual dividido pelo necessário; `onPace` quando alcança |
| `projectedFinish` | Quando acaba no ritmo atual; `null` sem ritmo |

Os minutos usam as páginas/h do próprio grupo (`pagesPerHourFrom: "own"`) ou, se ele não teve leitura nos 14 dias, as de
tudo o que foi lido (`"overall"`).

**`card_progress`** devolve `cards`: `uid`, `cardId`, `title`, `subject`, `workspaceId`, `done`, `remainingPages` (0 em
card concluído; `null` se desconhecido), `documentsWithUnknownPages`, `documentsNotFound` (menções que já não existem),
`documents` (`pages`, `pagesBehind`, `remainingPages`, `read`, `readAt`), `totalSeconds`, `secondsLast14Days`,
`pagesLast14Days` e, com data, `requiredPagesPerDay`. A marca é o marcador do Plano; cards sem ela ficam de fora.

**`study_time`** devolve `periods` com `start`, `end`, `days`, `seconds`, `hours`, `readingSeconds`, `cardsSeconds`,
`practiceSeconds`, `manualSeconds`, `practiceTotalSeconds` (cards e questões juntos), `studiedDays`, `goalDays` e, por
semana e com `weeklyGoalHours`, `weeklyGoalRatio` (semana cortada pelo intervalo compara com a meta inteira). Semanas vão
de segunda a domingo. O topo traz `totalSeconds`, `averageHoursPerWeek`, `currentStreakDays`, `longestStreakDays` (dias com
estudo) e `currentGoalStreakDays`, `longestGoalStreakDays` (dias com a meta batida), calculadas sobre todo o histórico; o
dia de hoje ainda sem estudo não quebra a sequência. A meta diária é a do argumento, senão a do workspace pedido, senão 60
(`dailyGoalFrom` diz qual). Livros do Acervo não têm workspace e contam em todos.

Exemplos:

```json
{"name": "reading_pace", "arguments": {"targetDate": "2027-04-11"}}
{"name": "study_time", "arguments": {"days": 56, "weeklyGoalHours": 20}}
```

### Revisões vencidas e acerto

Somente leitura.

| Ferramenta | Argumentos (todos opcionais) | O que devolve |
|---|---|---|
| `due_reviews` | `workspaceId`, `includeArchived` | Cartões de revisão esperando em cada workspace |
| `study_accuracy` | `from`, `to` ou `days` (padrão 84); `groupBy` (`day`, `week` padrão, `month`); `workspaceId`, `includeArchived`, `limit` (padrão 500, até 2000), `offset` | Acerto por workspace e tópico, no total e ao longo do tempo |

**`due_reviews`** traz `today`, `overdue` e `dueToday` no total e, em `workspaces`: `overdue` (venceram antes do dia de
estudo de hoje), `dueToday` (vencem até o fim dele), `oldestDue` (instante UTC do mais antigo, `null` sem nenhum) e
`oldestOverdueDays`. Só contam cartões aprovados já estudados; os nunca estudados não vencem.

**`study_accuracy`** separa `cards` (revisões; certa quando a nota é Difícil ou melhor) de `questions` (respostas de
questões), cada um com `total`, `good` e `accuracy` (0 a 1; `null` sem respostas). O topo traz os totais do intervalo e
`topics` (um por workspace e tópico; `topic` `null` é o que não tem tópico); `periods` traz uma linha por período
(`start`: o dia, a segunda-feira da semana ou o primeiro do mês), workspace e tópico que teve resposta. Itens arquivados e
pré-testes não contam.

### Etiquetas dos materiais

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `set_material_tags` | `workspaceId`, `materialId`, `tags` (lista inteira; `[]` tira todas) | Troca as etiquetas de um material |
| `add_material_tags` | `workspaceId`, `tags`, `materialIds` (opcional; sem ele, todos os materiais) | Adiciona, tudo ou nada |
| `remove_material_tags` | `workspaceId`, `tags`, `materialIds` (opcional) | Tira (a marca pode ser escrita de novo) |

As três devolvem `{"materials": [...]}` com os materiais como ficaram. Etiquetas são **sempre gravadas em maiúsculas**,
pelo MCP e pelo app, nos materiais e nas tarefas do Plano; escrever de novo uma que estava em minúsculas a converte.
Cada uma tem até 40 caracteres e um material até 30.

### Tópicos e itens

| Ferramenta | Argumentos | O que faz |
|---|---|---|
| `create_topic` | `workspaceId`, `name` | Cria um tópico vazio; devolve o tópico |
| `rename_topic` | `workspaceId`, `topicId`, `name` | Renomeia (nome repetido é recusado) |
| `set_items_topic` | `workspaceId`, `itemIds`, `topic` (nome ou `null`) | Move cards e questões de tópico (cria o nome novo); `null` tira do tópico |
| `update_item` | `workspaceId`, `itemId`; `front`, `back`, `topic`, `options`, `answer` | Muda só o que foi dado; o agendamento fica. Em questão, `front` é o enunciado e `back` o comentário |
| `archive_item` | `workspaceId`, `itemId` | O "descartar" da tela: sai do estudo, o histórico fica |
| `restore_item` | `workspaceId`, `itemId` | Traz de volta |

Valem para qualquer cartão ou questão do workspace, não só os criados pelo MCP.

### Estudo (por workspace)

Leitura: `list_items`, `get_card`, `list_topics`, `list_materials`, `material_chunks`,
`search_library`, `study_today`, `study_summary`, `study_next`, `review_runs`, `review_list`, `notebook_errors`.

Escrita: `create_item` (card ou questão, sempre com origem `manual`), `study_rate` (nota de um card), `notebook_make_card`,
`import_material_url`, `import_material_text`.

### Exemplos

Criar de uma vez três tarefas com marcador, na coluna Fazendo, no começo dela:

```json
{"name": "create_plan_tasks", "arguments": {
  "subject": "Português", "state": "doing", "position": "start", "idempotencyKey": "aula-12",
  "tasks": [
    {"title": "Ler o capítulo 3", "markers": ["Teoria"], "dueDate": "2026-12-30"},
    {"title": "Questões de interpretação", "markers": ["Questões"], "description": "Lista 1\nLista 2"},
    {"title": "Revisar anotações", "tags": ["revisao"]}
  ]}}
```

Ver o efeito de arquivar sem arquivar: `{"name": "archive_plan_task", "arguments": {"taskUid": "...", "dryRun": true}}`.

Pelo cliente de linha de comando do MCP Inspector:

```sh
npx @modelcontextprotocol/inspector --cli http://127.0.0.1:47654/mcp --transport http \
  --header "Authorization: Bearer <token>" --method tools/call --tool-name move_plan_task \
  --tool-arg taskUid=<uid> --tool-arg state=done
```

## Protocolo

Streamable HTTP, só respostas JSON (sem fluxo SSE), `POST /mcp`. Versões do protocolo aceitas: 2025-11-25, 2025-06-18,
2025-03-26 e 2024-11-05. É feito sobre o servidor HTTP do JDK, sem biblioteca nova.
