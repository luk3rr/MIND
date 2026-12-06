# Desenho — sync-live

## 1.6 Rough mockups / 2.5 Refined mockups

Arquivo: `mockups/sync-live.html` (autocontido, dados fictícios, temas escuro e claro, janela estreita, 12 telas e estados).

| Tela ou estado | O que mostra | Requisitos |
|---|---|---|
| Dispositivos: ao vivo, pausada, sem par, falha | Estado da troca ao vivo, Pausar ou Retomar, Sincronizar agora, situação de cada aparelho | D-4, D-7 |
| Lista atualizada | Lista que recebe linhas novas sem mexer na rolagem nem no filtro, com aviso discreto | D-6 |
| Editor aberto | Rascunho mantido e aviso de que o item mudou em outro aparelho, com Ver a versão nova e Manter a minha | D-6 |
| Versões substituídas, vazio, restaurar, recusada | Lista, confirmação e recusa com motivo | D-3 |
| Workspaces: coleções | Coleções que chegam de outro aparelho; juntar coleções de mesmo nome | D-2 |
| Histórico juntado | Trocas seguidas juntadas em uma linha | D-8 |

### Assumptions & open questions

- Nenhuma.

## 2.1 Codebase analysis

Base: `.aidlc/codekb/MIND/`, as intents 261203 a 261205 e o código em `8885010` (ver 2.1 em `requirements.md`).

| Área | Como é hoje | O que muda | Onde |
|---|---|---|---|
| Avisar o par | O aviso (`pull-request`) só sai no fim de uma troca | Sai também depois de uma gravação e depois de uma troca que trouxe algo, para os outros pares | `core/.../sync/SyncEngine.kt`, nova `LiveSync` |
| Gravar | Três portas de escrita: `SqlWritableWorkspaceStore.write`, `SqlPlanningStore.write`, `SqlCollectionsStore.write` | Cada uma avisa, depois de confirmar a transação, que gravou | `data/.../SqlStores.kt`, `SqlPlanningStore.kt`, `SqlCollectionsStore.kt` |
| Telas | Cada `*Screen` lê o seu `*Model.load()` ao entrar na composição | Uma revisão de dados vinda do núcleo entra na chave do efeito; ao mudar, a tela visível relê | `ui/.../app/*Screen.kt`, `AppModel` |
| Coleções | `collections.db` com `uid`, apagado por marca, `change`, `writer`; sem troca | Migração `0001` com as tabelas de troca e `merged_into`; regras; alvo `collections` | `data/migrations/collections/`, `data/.../exchange/` |
| Versões que perderam | `sync_discarded` em cada banco, sem leitura | Leitura e restauração por `ChangeLog` | `data/.../exchange/BatchMerge.kt`, `RowExchange.kt` |
| Histórico | Uma linha por troca com mudança | Junta trocas seguidas | `core/.../sync/ExchangeHistory.kt` |

## 2.6 Domain design

```mermaid
flowchart LR
  ST[(workspace.db / planning.db / collections.db)] -->|gravou| WS[WriteSignal]
  WS --> LS[LiveSync: espera, pending, espera crescente, pausa]
  LS -->|pull-request| PEER[Par]
  PEER -->|troca completa, como hoje| ENG[SyncEngine]
  ENG --> EX[Exchange: junta numa transacao]
  EX --> DC[DataChanged]
  DC --> LS
  DC --> UI[AppModel: revisao de dados]
  UI --> SCR[Telas visiveis: load]
  DC -. so o que mudou .-> ED[Editor aberto: aviso]
```

A gravação avisa; `LiveSync` espera, vê se o par tem o que falta e pede que ele puxe. A troca em si é a de sempre
(protocolo 2 da intent anterior, mais as coleções). Depois de aplicar, o núcleo publica `DataChanged`, que as telas
usam, e `LiveSync` repassa aos outros pares o que veio de um deles.

### ADRs

| ADR | Decisão | Motivo e consequência |
|---|---|---|
| ADR-1 | `ChangeWriter` ganha `onWritten`, chamado depois da transação confirmada nas três portas de escrita. O núcleo transforma isso em `WriteSignal(kind)` com `kind` = workspace (id), planejamento ou coleções | Uma porta só por banco: nenhuma gravação escapa, e nada precisa varrer o banco. Escrever em tabela que não troca também avisa; `pending` filtra |
| ADR-2 | `LiveSync` (novo, no `core/sync`) espera 2 s sem gravação nova (ou 10 s desde a primeira, para não adiar para sempre), depois avisa cada par visível e ligado ao que mudou, no máximo um aviso por par e assunto em andamento. O aviso é o `pull-request` que já existe | FR-1, FR-2. Nenhuma mensagem nova; o par decide o que puxar |
| ADR-3 | Antes de avisar, `pending(par)` com a identidade de log que o par informou na última troca (guardada em memória por par e assunto). Sem identidade conhecida, avisa. Depois de uma troca que trouxe algo de um par, `LiveSync` avisa os outros pares do mesmo assunto, não o de onde veio | FR-3. A exportação já deixa de fora o que veio do próprio par, então o aviso de volta seria vazio; evitá-lo corta a conversa à toa. Três aparelhos: B para A, A repassa a C |
| ADR-4 | Falha ou par inalcançável: espera crescente de 1, 2, 4 e até 10 minutos por par; nova gravação ou o par reaparecer na descoberta zera a espera. O estado da espera aparece em `SyncStatus` como "com falha" | FR-4 |
| ADR-5 | A pausa fica em `SyncState` (local, nunca sincroniza), com o mesmo armazenamento dos pareados. Pausado: `LiveSync` não avisa, `pullRequested` é ignorado (a resposta é 202, para não revelar nada) e `found` não troca. `syncNow` ignora a pausa | FR-5, D-7 |
| ADR-6 | O protocolo passa à versão 3: `workspaces` pode listar também `collections` (sem precisar de vínculo, como `planning`); `pull-request` aceita `collections`. Sem compatibilidade com a 2 | FR-12, FR-18, M-41. A recusa por versão já existe e explica o que fazer |
| ADR-7 | `DataChanged(syncId, kinds, itemIds)` é publicado por `SyncApi.dataChanged: SharedFlow`. `kinds` são os nomes das entidades; `itemIds` são os ids locais de cards e questões tocados (nulo se passar de 200). Não carrega conteúdo | FR-7, FR-9. Sem conteúdo: as telas releem pela API de sempre e ficam sob as mesmas regras de acesso |
| ADR-8 | O `AppModel` guarda `dataRevision` por assunto (workspace aberto, planejamento, coleções), um número que sobe a cada `DataChanged` pertinente e que as telas põem na chave do `LaunchedEffect` do seu `load()`. Só a tela composta relê; as outras leem ao abrir, como já fazem. Pelo menos 1 s entre duas leituras da mesma tela | FR-8, FR-11. Uma mudança pequena em cada tela, sem observador novo por modelo |
| ADR-9 | Cada `load()` das telas tocadas passa a ser seguro para repetir: mantém a rolagem, a página, o filtro e a seleção, e não troca o item que está sendo respondido nem o texto de um editor com rascunho. O que hoje reinicia isso é corrigido com um teste que falhava antes | FR-8, FR-10, NFR-4 |
| ADR-10 | O editor de card e de questão compara `itemIds` do sinal com o item aberto. Com rascunho não salvo, mostra o aviso (D-6); sem rascunho, relê em silêncio. "Ver a versão nova" pergunta antes de trocar o texto | FR-9, D-6 |
| ADR-11 | As coleções seguem o desenho do planejamento: migração `collections/0001` com `sync_log`, `sync_peer`, `sync_discarded` e `collection.merged_into`; regras `COLLECTIONS_RULES` (`collection`: apagar vence, junta por nome sem diferenciar maiúsculas; `collection_workspace`: vale a gravação mais recente, `workspace_uid` viaja como está); `CollectionsTarget` com o id `collections`; a sessão ganha `exchanging` | FR-12, FR-13. `workspace_uid` é uma identidade global, não precisa de tradução |
| ADR-12 | Importar ou restaurar o backup das coleções chama o mesmo `forget` do planejamento: identidade de log e cursores esquecidos | FR-14, M-45 |
| ADR-13 | `ChangeLog` ganha `lost(limit)` e `restore(entity, uid, replacedAt)`. A restauração é uma troca de um só item: reaplica a versão perdida como mudança nova (carimbo de agora, aparelho local), guarda a que valia em `sync_discarded`, faz a cópia de antes e vale numa transação. Recusa sem alterar se uma referência (`Ref`) da versão não aponta para uma linha viva, ou se o nome (tópico, pasta, coleção) já é de outra linha viva | FR-15, FR-16. Reaproveita as regras de linha; nada novo para o formato do banco |
| ADR-14 | `ExchangeHistory` junta, ao gravar, uma entrada nova com a anterior quando aparelho, assunto, direção e resultado coincidem e a anterior tem menos de 2 minutos; soma as contagens e os nomes (ainda no limite de 100 por tipo) e guarda a hora do início e do fim | FR-17, D-8 |

### Dados novos

| Onde | O quê | Viaja? |
|---|---|---|
| `SyncState.paused` | pausa da troca automática | não |
| `collection.merged_into` e as três tabelas locais em `collections.db` | ADR-11 | `merged_into` sim; as tabelas locais não |
| `DataChanged` | sinal em memória | não |
| entradas do histórico | campos `from` e `to` e contagem de trocas juntadas | não |

### Fluxo ao vivo

```mermaid
sequenceDiagram
  participant A as Aparelho A
  participant B as Aparelho B
  participant C as Aparelho C
  A->>A: grava (WriteSignal)
  Note over A: espera 2 s, pending para B e C
  A->>B: pull-request
  A->>C: pull-request
  B->>A: troca completa (hello, changes, result)
  B->>B: junta numa transacao, DataChanged, telas relem
  C->>A: troca completa
  Note over B,C: B e C nao se avisam de volta o que veio de A
```

### Assumptions & open questions

- ASSUMPTION A-7: a espera de 2 s e o teto de 10 s são ajustáveis só no código; não viram configuração da pessoa. [ADR-2]
- ASSUMPTION A-8: o protocolo 3 recusa um par com 2 pelo texto existente ("Atualize o MIND nos dois"); o app não está em produção. [M-41]

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 aviso ao par"] --> U2["UNIT-2 dados novos e telas do estudo"] --> U3["UNIT-3 demais telas e editor"] --> U4["UNIT-4 controles e historico"]
  U1 --> U5["UNIT-5 colecoes na troca"] --> U6["UNIT-6 colecoes na tela"]
  U5 --> U7["UNIT-7 lista de versoes substituidas"] --> U8["UNIT-8 restaurar"]
  U4 --> U9["UNIT-9 convergencia ao vivo e fechamento"]
  U6 --> U9
  U8 --> U9
```

| Unit | Entrega | Requisitos | ADRs |
|---|---|---|---|
| UNIT-1 (esqueleto) | `WriteSignal` nas três portas; `LiveSync` com espera, `pending`, repasse, espera crescente e pausa gravada; estado no `SyncStatus`; testes de núcleo com pares simulados (dois e três aparelhos) | FR-1 a FR-5, FR-19, FR-20; NFR-2 | 1 a 5 |
| UNIT-2 | `DataChanged`, `dataRevision` e as telas do estudo (Hoje, Estudar, Praticar, Biblioteca, Itens, Tópicos) relendo sem perder estado | FR-7, FR-8, FR-10, FR-11; NFR-4 | 7 a 9 |
| UNIT-3 | Demais telas (Plano e quadro, Estatísticas, Caderno, Chat, Revisão, Gerar, Tempo) e o aviso do editor aberto | FR-8, FR-9; NFR-4 | 8 a 10 |
| UNIT-4 | Tela de Dispositivos: estado ao vivo, Pausar ou Retomar, Sincronizar agora; histórico juntado; capturas dos dois temas | FR-6, FR-17; NFR-8 | 5, 14 |
| UNIT-5 | Coleções na troca: migração `0001`, regras, junção de nome, alvo, protocolo 3, contrato e vetores, esquecer ao restaurar backup | FR-12 a FR-14, FR-18; NFR-5, NFR-6 | 6, 11, 12 |
| UNIT-6 | Coleções na tela: o painel de Workspaces e o menu de troca relêem com o sinal; nomes das trocas e do histórico | FR-8, FR-13 | 7, 8, 11 |
| UNIT-7 | `lost()` nos três bancos e a tela "Versões substituídas" | FR-15; NFR-8 | 13 |
| UNIT-8 | `restore()` com as recusas e os diálogos | FR-16 | 13 |
| UNIT-9 | Convergência ao vivo com dois e três aparelhos (sorteios de semente fixa e varredura larga), medidas do workspace grande, contrato e documentação, fechamento | NFR-1, NFR-3, NFR-6, NFR-7 | todos |

### Assumptions & open questions

- ASSUMPTION A-9: nove units (D-5); se uma delas crescer durante a construção, o plano é reaberto com o dono, sem
  esconder o desvio. [D-5]
