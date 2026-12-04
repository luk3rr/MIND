# Design — sync-live-feasibility

## 2.1 Codebase analysis

Base: `.aidlc/codekb/MIND/` (rascunho de 2026-12-03). Os commits posteriores são de limpeza e qualidade, sem mudar o
desenho; em vez de refazer a revisão área por área, esta seção aprofunda só a sincronização. Linha de base: CI verde
no commit `66c647b` (Linux, Windows e Android).

```mermaid
flowchart LR
  UI[Telas] --> API[Servicos do core]
  API -->|write: uma transacao| ST[SqlWritableWorkspaceStore]
  ST -->|sobe o vetor| DB[(workspace.db)]
  DISC[Descoberta na rede] --> ENG[SyncEngine]
  ENG --> RUN[SyncRunner: compara vetores]
  RUN -->|snapshot inteiro| APPLY[SnapshotApplier: troca o arquivo]
  APPLY --> DB
  RUN <-->|HTTPS pareado| PEER[Outro aparelho]
```

| Área                  | Como é hoje                                                                                                     | O que a sincronização contínua pede                              | Onde |
| --------------------- | --------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- | ---- |
| Disparo da troca      | Ao descobrir um aparelho pareado (com intervalo mínimo), a pedido dele ou pelo botão; **gravar não dispara nada** | Avisar o outro depois de cada escrita, agrupando rajadas          | `core/.../sync/SyncEngine.kt` |
| Decisão               | Um vetor por workspace: igual, um lado mais novo ou conflito                                                    | Saber o que mudou desde a última troca com cada aparelho          | `core/.../sync/SyncRunner.kt` |
| Transporte            | Snapshot do banco inteiro e imagens que faltam                                                                  | Mensagens com só as linhas mudadas e os arquivos que faltam       | `data/.../FileSnapshotStore.kt` |
| Aplicação             | Fecha a sessão, troca o arquivo e guarda cópia                                                                  | Aplicar numa transação sobre o banco aberto                       | `data/.../SnapshotApplier.kt`, `OpenWorkspaces.swapping` |
| Telas                 | Não há aviso geral de "os dados mudaram"; a tela Hoje mostra o que chegou                                        | As telas abertas precisam se atualizar sem atrapalhar quem digita | `ui/.../HojeScreen.kt` |
| Captura da escrita    | Todo uso de caso grava por `write { }`, que já sobe o vetor na mesma transação                                  | Ponto natural para registrar as mudanças (ou gatilhos no banco)   | `data/.../SqlStores.kt` |
| Agenda dos cards      | `rate` grava o estado novo e uma linha no histórico, com o estado anterior; desfazer apaga a linha              | Candidata a ser recalculada a partir do histórico unido           | `core/.../study/ReviewService.kt` |

**Reaproveitável sem mudança de ideia:** identidade e pareamento, TLS com certificado fixado, descoberta, o vetor de
versões como conceito, a transferência de imagens por hash e as cópias de segurança. O snapshot continua útil para o
primeiro envio de um workspace a um aparelho novo.

### Assumptions & open questions

- ASSUMPTION A-4: o recálculo da agenda a partir do histórico reproduz o estado gravado; o protótipo verifica.

## 2.6 Domain & components

### Alternativas

| Alternativa | Como funciona | A favor | Contra |
| ----------- | ------------- | ------- | ------ |
| **A. Registro de mudanças por linha, código próprio** (recomendada) | Gatilhos no banco anotam que linha mudou e quando; os aparelhos trocam só o que o outro não viu e juntam linha a linha | Envia pouco, atende os 5 s; sem dependência; reaproveita transporte e pareamento | Identidade comum, marcas de apagado e regras por tabela ficam por nossa conta |
| B. Registro de operações | Cada caso de uso vira uma operação repetida no outro lado | Preserva a intenção | Todo caso de uso precisa ser reproduzível; mudança grande e frágil entre versões |
| C. Extensão CRDT (cr-sqlite) | Extensão nativa faz a fusão por coluna | Fusão pronta | Biblioteca nativa a empacotar e carregar em Linux, Windows e Android; não confirmei suporte a Android nem as limitações de esquema; um relatório automático de terceiros (2026-05) a aponta parada há cerca de dois anos [src: https://repopilot.app/r/vlcn-io/cr-sqlite] |
| D. Cópias inteiras com comparação a três | Guarda a última cópia comum com cada aparelho e compara linhas a cada troca | Sem gatilhos nem marcas de apagado | Transfere e compara o banco inteiro a cada alteração; os trechos dos materiais pesam |

Identidade das linhas (dentro da alternativa A):

| Opção | Mudança no código | Risco |
| ----- | ----------------- | ----- |
| **I-A. Coluna `uid` global, ids locais mantidos** (recomendada) | A tradução entre ids fica na camada de sincronização, inclusive no JSON das citações | Esquecer uma referência na tradução |
| I-B. UUID como chave primária | Todo o app passa a usar texto como id | Mudança muito grande |
| I-C. Faixas de ids por aparelho | Quase nenhuma no app | Atribuir faixas sem repetição é frágil e o inteiro de 32 bits limita |

### Componentes

```mermaid
flowchart LR
  W[Escritas do app] --> DB[(workspace.db)]
  DB -->|gatilhos| LOG[sync_row: uid, carimbo, apagado]
  LOG --> EXP[Exportar o que o par ainda nao viu]
  EXP <-->|mensagens pareadas| NET[Outro aparelho]
  NET --> MERGE[Fusao: traduz ids, aplica regras]
  MERGE --> DB
  MERGE --> LOST[sync_discarded: versoes substituidas]
  MERGE --> UI[Aviso de dados mudados]
```

| Componente | Responsabilidade |
| ---------- | ---------------- |
| Registro de mudanças | Uma entrada por linha sincronizada: `uid`, carimbo, aparelho de origem e se foi apagada |
| Relógio | Carimbo lógico híbrido: segue o relógio do aparelho sem nunca andar para trás do que já viu |
| Exportação | Linhas mudadas desde o cursor de cada par, com referências por `uid` |
| Fusão | Aplica numa transação, em ordem de dependência; repetir não muda o resultado |
| Regras por tabela | As ADRs abaixo |
| Perdedoras | Guarda a versão substituída para a lista de restauração |

### ADRs

| ADR | Decisão | Motivo |
| --- | ------- | ------ |
| ADR-1 | Alternativa A, com gatilhos no banco | Pega também as cascatas e o SQL direto, e grava na mesma transação [src: F-4, F-5, F-6] |
| ADR-2 | Identidade I-A: `uid` por linha; ids locais não viajam | Menor mudança no app [src: F-1, F-2] |
| ADR-3 | Conflito por linha: vence o maior par (carimbo, aparelho); a outra versão vai para as perdedoras | Atende "a mais recente" e dá o mesmo resultado nos dois lados [src: D-3, FR-4] |
| ADR-4 | Apagar é uma mudança como as outras, com marca; filha de pai apagado segue o pai e é guardada nas perdedoras | [src: C-5] |
| ADR-5 | Histórico (revisões, respostas, sessões, mensagens) só acrescenta; a linha do estado do card segue a ADR-3 | A revisão mais recente define a agenda sem recálculo [src: FR-7] |
| ADR-6 | Tópicos de mesmo nome se unificam no de menor `uid`; as referências passam para ele | O nome é único [src: F-7, FR-8] |
| ADR-7 | Contadores que se derivam dos itens são recalculados após a fusão; os demais só o aparelho que gerou escreve | [src: F-8, FR-9] |
| ADR-8 | `job` e `job_id`, índices de busca e vetores de busca são locais e não viajam | São estado do aparelho ou derivados [src: F-10] |
| ADR-9 | Troca: após cada escrita (com agrupamento) o aparelho avisa o par, que busca as mudanças; o snapshot fica para o primeiro envio | [src: FR-1, NFR-1] |
| ADR-10 | Os dados atuais ganham `uid` na migração; aparelhos que já compartilham um workspace precisam partir da mesma cópia migrada | Duas migrações independentes dariam `uid` diferentes às mesmas linhas, a menos que o `uid` das linhas antigas seja derivado do workspace, tabela e id [src: FR-11] |

### Assumptions & open questions

- ASSUMPTION A-6: marcas de apagado podem ser descartadas quando todos os pares do workspace já as receberam.
- A confirmar no protótipo: ordem de aplicação com chaves estrangeiras ativas e referências cruzadas entre itens.

## 2.7 Units of work

O protótipo é descartável: só testes, sobre bancos fictícios criados com as migrações reais, sem tocar no código do
produto.

```mermaid
flowchart LR
  U1[UNIT-1 formato e criacoes] --> U2[UNIT-2 choques] --> U3[UNIT-3 revisoes e convergencia]
```

| Unit   | Entrega                                                                                       | Casos       | ADRs |
| ------ | --------------------------------------------------------------------------------------------- | ----------- | ---- |
| UNIT-1 | Conversão de um banco atual (`uid`, registro, gatilhos) e troca de criações entre duas cópias | PR-4, PR-1  | 1, 2, 6, 8, 10 |
| UNIT-2 | Relógio, edições e apagamentos em choque, perdedoras                                          | PR-2        | 3, 4 |
| UNIT-3 | Histórico, estado do card, contadores, repetição e ordem de entrega; medidas e recomendação   | PR-3, NFR-3 | 5, 7 |

### Assumptions & open questions

- ASSUMPTION A-7: a troca no protótipo é uma chamada entre dois bancos no mesmo processo; a rede fica estimada.

## 3.5 O que a construção mudou no desenho

O protótipo confirmou a alternativa A com a identidade I-A, mas mostrou que o apagamento físico é a parte cara. O fluxo
de fusão que saiu dele:

```mermaid
flowchart TD
  C[Mudanca que chegou] --> T{topico com nome ja usado?}
  T -->|sim| U[unificar no menor uid e guardar o apelido]
  T -->|nao| D{e um apagamento?}
  D -->|sim| N{algo usou a linha depois?}
  N -->|sim| R[reviver e devolver vinculos ao outro lado]
  N -->|nao| X[apagar e guardar perdedoras]
  D -->|nao| P{o que ela aponta esta aqui?}
  P -->|ainda nao| W[esperar]
  P -->|sim| V{versao mais nova?}
  V -->|sim| A[aplicar e guardar a perdedora]
```

| Ajuste | O que mudou | Motivo |
| ------ | ----------- | ------ |
| ADR-3 e ADR-5 | O estado do card nunca entra nas perdedoras; "a mais recente" é a gravação de carimbo mais alto, não o horário escrito na revisão | A revisão perdedora continua no histórico |
| ADR-4 | Esvaziar um vínculo porque o alvo foi apagado não conta como edição; reviver devolve só o que o apagamento tirou ou desligou, sem passar por cima do que o outro lado escreveu depois | Antes, reviver sobrescrevia uma nota posterior |
| ADR-4 | Uma linha que chega antes daquilo que ela aponta espera | Aplicar na hora perdia o vínculo para sempre |
| ADR-6 | Os apelidos de tópico se encadeiam, apagar um tópico unificado apaga também os apelidos, e um apagamento anterior à unificação não desfaz o tópico | Sem isso as cópias divergiam |
| ADR-7 | Os três contadores de revisão não viajam; cada aparelho os calcula dos itens. "Aprovado sem editar" vira um fato guardado no item | O formato de hoje não permite deduzir esse fato depois |
| ADR-10 | A conversão também refaz o gatilho do índice de busca (`chunk_au` só no texto) e cria índices em `item (run_id, ...)` e `review_log (item_id)` | O preenchimento do `uid` corrompia o índice; sem os índices a fusão levava segundos |

**Revisão recomendada para o produto (ADR-11, não prototipada):** nas tabelas sincronizadas, apagar passa a ser marcar
(`deleted_at`) em vez de remover a linha. Reviver vira desmarcar, e somem as peças em que se concentraram os defeitos:
devolver vínculos, guardar números de linhas apagadas e parte das regras de tópicos. É uma hipótese a provar.

### Assumptions & open questions

- ASSUMPTION A-8: com apagamento por marca, as divergências que sobraram desaparecem. Não foi provado.

