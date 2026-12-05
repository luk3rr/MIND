# Desenho — study-planning

> **Situação: mockups aprovados pelo dono em 2026-12-04.** Desenho técnico (2.6 e 2.7) aprovado em 2026-12-04, com A-4 e A-5.

## 1.6 Rough mockups

O ponto de partida foram rascunhos já aceitos como direção: a fila no topo, o board de um assunto e a visão global
com filtros. O fluxo proposto:

```mermaid
flowchart LR
  F["Faixa (telas do Plano)"] -->|tocar num assunto| B[Board do assunto]
  M[Menu: Plano] --> C[Aba Ciclo]
  M --> T[Aba Tarefas]
  C -->|tocar num assunto| B
  C -->|Organizar fila| O[Diálogo da fila]
  B -->|abrir ou criar| D[Diálogo da tarefa]
  B -->|Raias| R[Diálogo de raias]
  T -->|abrir| D
  B -->|Abrir workspace| W[Workspace]
```

Navegação do planejamento: a faixa e a aba Ciclo levam ao board; os diálogos editam a fila, as raias e as tarefas.

### Assumptions & open questions

- Nenhuma além das de requirements.md.

## 2.1 Codebase analysis

Base: `.aidlc/codekb/MIND/` (rascunho de 2026-12-03; os commits de código posteriores são de limpeza e qualidade).

| Área      | Como é hoje                                                                 | Efeito nesta intent | Onde |
|-----------|-----------------------------------------------------------------------------|---------------------|------|
| Dados     | `app.db` guarda a lista de workspaces e configurações; cada workspace tem o seu banco | O planejamento cruza workspaces (OQ-1) | `codekb/MIND/data-model.md` |
| Sync      | Troca por workspace; o que está no `app.db` não viaja                        | OQ-1, OQ-2 | `docs/sync-protocol.md` |
| Menu      | `MenuEntry` define entradas e abas                                           | Entrada nova "Plano" (D-15) | `ui/.../app/MenuEntry.kt` |
| Moldura   | `ShellFrame`: menu lateral a partir de 840 dp, abas embaixo abaixo disso     | A faixa entra acima do conteúdo das telas do Plano, nas duas formas | `ui/.../app/ShellFrame.kt` |
| Controles | Componentes próprios em `ui/controls`; paleta em `theme/Palette.kt`          | Os mockups usam a mesma paleta e formas | `docs/guides/style-guide.md` |
| Nomes     | "card" é flashcard, "item" é card ou questão, *job* é tarefa em segundo plano (nome interno) | Termos D-2 e D-3 | `codekb/MIND/overview.md` |

### Assumptions & open questions

- Nenhuma além das de requirements.md.

## 2.5 Refined mockups

Arquivo: `mockups/study-planning.html` (autocontido, dados fictícios, temas escuro e claro, abas de telas e estados).

| Tela ou estado      | O que mostra | Requisitos |
|---------------------|--------------|------------|
| Ciclo               | Colunas por assunto com posição, barra e número, tarefas e filtros; "Concluídos" | FR-8, FR-18, FR-20 |
| Tarefas             | Todas as tarefas por estado, com assunto e raia, e os seis filtros | FR-19, FR-20 |
| Board               | Raias do assunto, cartões, "Estudar este agora", "Abrir workspace", "Concluir assunto" | FR-3, FR-8 a FR-12, FR-17 |
| Tarefa              | Diálogo com raia, categorias, descrição, tags, prazo (calendário) e tarefa pai | FR-12 a FR-15, FR-17 |
| Fila                | Diálogo: ordem, novo assunto, vínculo com workspace, apagar | FR-2 a FR-4 |
| Raias               | Diálogo: nome, estado, ordem, apagar com destino | FR-11 |
| Faixa recolhida     | A faixa em uma linha, com o atual, o próximo e Avançar | FR-5 a FR-7 |
| Fora do Plano       | A tela Hoje, sem a faixa | FR-5 |
| Fila acabada        | Todos os assuntos concluídos | FR-8 |
| Vazio               | Planejamento sem assuntos | FR-2 |
| Carregando e erro   | Estados de carga e falha | NFR-6 |
| Somente leitura     | Outro escritor ativo: ações desligadas | A-3 |

Não há estado "sem provedor": o planejamento não usa modelo (NFR-2).

**Interação.**

- Uma ação principal por área; "Avançar" fica na faixa, como ação secundária, com "Desfazer".
- Mover tarefa: arrastar no PC e "Mover" no cartão em qualquer plataforma.
- Ações destrutivas pedem confirmação, com o botão em `danger`.
- Abaixo de 840 dp: menu embaixo, raias empilhadas, faixa em linhas.
- Cor nunca é o único sinal: o atual diz "atual" e o prazo tem texto.

### Assumptions & open questions

- Fora do Plano (por exemplo, em Hoje) a faixa não aparece (D-9).

## 2.6 Domain design

Base: o estudo `261203-sync-live-feasibility` (recomendação: fundir por linha, com três condições) e D-16, D-17.

### Componentes

```mermaid
flowchart LR
  UI["ui: telas do Plano e faixa"] --> API["core: PlanningApi"]
  API --> SVC["core: planning (regras, filtros, ordem)"]
  SVC --> PORT["core: PlanningStore"]
  PORT --> SQL["data: SqlPlanningStore"]
  SQL --> DB[("planning.db")]
  DB -->|gatilhos| CH["tabela change"]
  API -->|abrir workspace e ler o identificador| WS[("workspace.db: meta")]
  API -->|faixa recolhida| APP[("app.db: setting")]
  CH -.->|BL-42| PEER["outros aparelhos"]
```

| Componente | Responsabilidade | Atende |
|---|---|---|
| `core/planning` (modelo) | Retrato do planejamento já sem o que está apagado, com as regras de leitura; filtros e progresso como funções puras | FR-4, FR-17 a FR-20, NFR-5 |
| `core/planning` (casos de uso) | Cada ação lê, valida e grava numa transação; devolve o retrato novo e, quando há desfazer, o que é preciso para ele | FR-2, FR-7 a FR-16, NFR-6 |
| `PlanningApi` em `CoreApi` | Porta das telas; só grava com a pasta liberada e sem outro escritor | A-3 |
| `SqlPlanningStore` | Cria e migra o `planning.db` na primeira gravação; leitura e escrita | FR-1, NFR-1 |
| `PlanningModel` (ui) | Um só para o app, acima do workspace aberto; guarda tela, filtros e desfazer | FR-1, FR-5 |

### Dados (`planning.db`)

```mermaid
erDiagram
  subject ||--o{ lane : tem
  subject ||--o{ task : tem
  lane ||--o{ task : agrupa
  task ||--o{ task : "pai (um nivel)"
  task ||--o{ task_marker : marca
  marker ||--o{ task_marker : ""
  task ||--o{ task_tag : etiqueta
  queue ||--o| subject : "atual"
```

| Tabela | Colunas principais | Observação |
|---|---|---|
| `subject` | `uid`, `title`, `rank`, `workspace_uid`, `seen_at`, `completed_at` | Assunto |
| `lane` | `uid`, `subject_uid`, `title`, `state` (`todo`, `doing`, `done`), `rank` | Raia |
| `task` | `uid`, `subject_uid`, `lane_uid`, `parent_uid`, `title`, `description`, `due_date`, `rank` | Tarefa |
| `marker` | `uid`, `title`, `rank` | Teoria e Questões nascem com `uid` fixo, igual em todo aparelho |
| `task_marker` | `uid` = tarefa + marcador | Marcar e desmarcar é a mesma linha |
| `task_tag` | `uid` = tarefa + tag normalizada, `title` | Idem |
| `queue` | uma linha, `uid` fixo, `current_uid` | Assunto atual |
| `change` | `entity`, `uid`, `seq`, `stamp`, `device` | Uma linha por linha alterada, escrita por gatilho |
| `writer` | `device`, `now_ms`, `last_stamp`, `last_seq` | Local, nunca viaja |

Toda tabela sincronizada tem `created_at` e `deleted_at`. A faixa recolhida é ajuste do aparelho (`app.db`).

### ADRs

| ADR | Decisão | Motivo e consequência |
|---|---|---|
| ADR-1 | Banco próprio `planning.db`, com migrações em `data/migrations/planning`, criado na primeira gravação | D-16. Chave do provedor, consentimento e custos continuam onde nunca viajam |
| ADR-2 | A chave de cada linha é um identificador global em texto; linhas que representam um par (marcador, tag) têm a chave derivada do par | Tabelas novas não precisam de tradução de ids (o estudo precisou nas antigas); dois aparelhos que marcam a mesma coisa chegam à mesma linha |
| ADR-3 | Apagar é preencher `deleted_at`; um gatilho recusa `DELETE` nas tabelas sincronizadas | Condição 2 do estudo. As marcas nunca são limpas nesta entrega (limpeza é do BL-42) |
| ADR-4 | Apagar marca só a linha pedida. O resto é derivado na leitura: tarefa de assunto apagado some; tarefa de raia apagada aparece na primeira raia; filha de pai apagado fica sem pai; vínculo com marcador apagado some | Sem cascatas nem "reviver filhos", onde o estudo achou os defeitos. As regras que mudanças simultâneas poderiam quebrar (pai com um nível, ao menos uma raia, atual válido) são garantidas na leitura |
| ADR-5 | Gatilhos anotam em `change` a ordem local (`seq`), um carimbo que nunca anda para trás (`max(relógio, anterior + 1)`) e o aparelho de origem | Mudança e registro na mesma transação. Para três aparelhos: cada par pede "depois do `seq` que já vi", o que foi recebido ganha `seq` local novo e assim passa adiante, e o par (carimbo, aparelho) descarta o eco |
| ADR-6 | Cada aparelho cria o seu `planning.db`; não há cópia inteira no primeiro envio | Linhas iniciais têm chave fixa e não entram no registro; identidade de aparelho nunca é duplicada por cópia |
| ADR-7 | A ordem é um texto comparável (`rank`) entre os vizinhos; mover altera uma linha só | Reordenações em aparelhos diferentes se juntam por linha; empate se resolve pelo `uid` |
| ADR-8 | O vínculo com workspace guarda o identificador `sync.workspace_id` da tabela `meta` do workspace, criado no ato de vincular se não existir; não liga a sincronização | O número do workspace em `app.db` é local. Consequência: vincular grava no `workspace.db` |
| ADR-9 | O assunto atual é o apontado em `queue`; se ele estiver concluído ou apagado, vale o próximo ativo na ordem | A faixa nunca fica sem atual enquanto houver assunto ativo |
| ADR-10 | "Visto há" conta dias de estudo (virada às 4 h), como o resto do app | Consistência com Hoje e Estatísticas |
| ADR-11 | O planejamento inteiro é lido em memória e filtrado em `core` | Com 30 assuntos e 500 tarefas cabe com folga; um teste mede (NFR-5) |

### Regras do avanço e do desfazer

```mermaid
sequenceDiagram
  participant P as Pessoa
  participant S as Planejamento
  P->>S: Avancar
  S->>S: assunto atual recebe "visto" agora
  S->>S: atual passa ao proximo ativo (volta ao comeco)
  S-->>P: faixa nova e "Desfazer"
  P->>S: Desfazer
  S->>S: restaura o atual e a data anterior (grava como mudanca nova)
```

O desfazer vive enquanto o app está aberto e vale para o último avanço.

### O que o formato prova e o que não prova

Um teste com três bancos aplica as mudanças de um no outro (regra: vence o maior par carimbo e aparelho) e confere que
os três terminam iguais. Essa fusão existe só no teste. Rede, cursores por par, perdedoras e limpeza das marcas são do
BL-42, que ainda pode pedir uma migração.

### Telas além do mockup aprovado

O mockup tem o botão "Editar marcadores" sem a tela correspondente (FR-13). Foi acrescentado o estado **Marcadores**:
um diálogo com nome, ordem, apagar com confirmação e "Adicionar marcador".

### Assumptions & open questions

- ASSUMPTION A-4: tarefas não são reordenadas à mão dentro da raia; entram no fim (nenhum requisito pede).
- ASSUMPTION A-5: o desfazer do avanço se perde ao fechar o app.

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 formato e faixa"] --> U2["UNIT-2 fila completa"] --> U3["UNIT-3 board e raias"] --> U4["UNIT-4 detalhes da tarefa"] --> U5["UNIT-5 visao global"]
```

| Unit | Entrega que a pessoa vê | Requisitos | Histórias | ADRs |
|---|---|---|---|---|
| UNIT-1 (esqueleto) | Menu Plano; criar assunto; faixa com atual e "visto há"; Avançar e Desfazer | FR-1, FR-4, FR-5, FR-7, FR-9; NFR-1, NFR-2, NFR-6 | US-1, US-2, US-3 | 1 a 3, 5 a 7, 9 a 11 |
| UNIT-2 | Organizar a fila (renomear, reordenar, apagar), concluir e devolver, recolher a faixa, ligar e abrir workspace | FR-2, FR-3, FR-6, FR-8 | US-4, US-10 | 4, 8 |
| UNIT-3 | Board do assunto, raias e tarefas (criar, editar, mover, apagar) | FR-10, FR-11, FR-12 | US-5 | 4, 7 |
| UNIT-4 | Marcadores, anotações, tags, prazo, tarefa pai (anotações e revisão mudadas na UNIT-6) | FR-13 a FR-17 | US-6, US-7, US-8 | 2, 4 |
| UNIT-5 | Visão do ciclo, todas as tarefas, filtros; desempenho, tela estreita e temas | FR-18 a FR-20; NFR-3, NFR-4, NFR-5 | US-9 | 11 |

### Assumptions & open questions

- Nenhuma além das de 2.6.

## Mudanças pedidas no gate final (D-20, UNIT-6)

- A migração `planning/0001` troca `stopped_at_note` por `description` e junta nela o que havia em `review_note`
  (com o prefixo "Revisar: "), sem perder texto; a coluna da revisão sai. A migração `0000`, já publicada na `main`,
  não é editada.
- Saem a revisão pendente (casos de uso, "Marcar como revisada", o desfazer na faixa e o filtro).
- O prazo usa o controle novo `DateField` (guia de estilo): o calendário abre embaixo do botão, no mês da data ou no
  de hoje; `core/planning/CalendarMonth` faz as contas do mês.
- Onde este desenho e o mockup aprovado ainda mostram "onde parei", "o que revisar" ou a data digitada, vale esta seção.
- D-21: na tela, os marcadores se chamam categorias; o código e o banco continuam com `marker`.
