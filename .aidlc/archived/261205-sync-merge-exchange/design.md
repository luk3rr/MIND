# Desenho — sync-merge-exchange

## 1.6 Rough mockups / 2.5 Refined mockups

Arquivo: `mockups/sync-history.html` (autocontido, dados fictícios, temas escuro e claro, janela estreita).

| Tela ou estado | O que mostra | Requisitos |
|---|---|---|
| Dispositivos | Botão discreto "Histórico"; aviso de que o planejamento vai a todo par; sem conflito | FR-12, FR-14, FR-15 |
| Histórico | Tabela: quando, aparelho, o quê, direção, itens, resultado | FR-15, FR-16 |
| Linha aberta | Nomes por tipo com criado, alterado ou apagado; quantas versões daqui foram substituídas | FR-2, FR-15 |
| Falha aberta | Motivo e que nada foi alterado | FR-15 |
| Vazio, carregando, erro ao ler | Estados da lista | FR-16 |

Não há estado "sem provedor": nada aqui usa modelo.

### Assumptions & open questions

- Nenhuma além das de requirements.md.

## 2.1 Codebase analysis

Base: `.aidlc/codekb/MIND/`, o estudo `261203-sync-live-feasibility`, a conversão `261204-sync-format-conversion` e o
código em `278ef82`.

| Área | Como é hoje | O que muda | Onde |
|---|---|---|---|
| Decisão da troca | Vetor por workspace: igual, um lado mais novo, conflito | Cursor por par sobre o registro `change` | `core/.../sync/SyncRunner.kt` |
| Transporte | HTTPS pareado; cópia inteira e imagens | Mesmas conexões; mensagens de mudanças e de resultado | `data/.../SyncRoutes.kt`, `TlsPeerClient.kt` |
| Aplicação | Fecha o workspace e troca o arquivo | Transação sobre o banco aberto; troca de arquivo só no aparelho novo | `data/.../SnapshotApplier.kt` |
| Formato | `uid`, `change`, `writer`, marcas de apagado | Migrações `workspace/0012` e `planning/0002` | `data/migrations/` |
| Planejamento | `planning.db` no formato, sem troca | Mesma fusão, com tabela de regras própria | `data/.../SqlPlanningStore.kt` |
| Telas | Dispositivos e Conflito | Conflito sai; Histórico entra | `ui/.../app/` |

O protótipo do ramo `spike/sync-live` foi lido só como referência. Com as marcas, saem dele "reviver", devolver
vínculos e guardar números de linhas apagadas.

### Assumptions & open questions

- Nenhuma.

## 2.6 Domain design

```mermaid
flowchart LR
  UI[Dispositivos e Historico] --> ENG[core: SyncEngine]
  ENG <-->|HTTPS pareado| PEER[Outro aparelho]
  ENG --> EX[porta: Exchange]
  EX --> EXP[exportar o que o par nao viu]
  EX --> MRG[fundir: uma transacao]
  EXP --> DB[(workspace.db / planning.db)]
  MRG --> DB
  MRG --> LOST[(sync_discarded)]
  MRG --> CUR[(sync_peer: cursores)]
  ENG --> HIS[(sync/history.json)]
```

### ADRs

| ADR | Decisão | Motivo e consequência |
|---|---|---|
| ADR-1 | A fusão é uma só, em `data`, dirigida por uma tabela de regras por entidade (colunas que viajam, referências, regra de apagar); serve ao workspace e ao planejamento | Esquecer uma coluna ou referência é pego por um teste que compara as regras com o esquema |
| ADR-2 | Cada linha tem uma chave de ordem total: (apagada, nas entidades em que apagar vence; carimbo; aparelho; valor canônico). Vence a maior; nenhuma linha é montada com pedaços de duas | A fusão fica comutativa e idempotente, então a ordem de chegada não muda o resultado. É o que substitui o "reviver" do protótipo [D-5] |
| ADR-3 | Apagar vence em material, tópico, conversa, revisão e intervalo (no planejamento: assunto, raia, tarefa e marcador). Agenda do card, imagem, ajuste, categoria e tag da tarefa seguem a gravação mais recente | D-5; são as linhas que o app sabe recriar |
| ADR-4 | Quando duas versões que não se viram se encontram, a que perde é guardada em `sync_discarded` (local) no aparelho que faz a fusão, na mesma transação. A agenda do card não é guardada | FR-2; a tela de restauração é de outra intent. Em estado inteiro ou repasse por terceiro, pode guardar uma versão apenas antiga |
| ADR-5 | Tópico juntado fica marcado como apagado e guarda `merged_into`; quem recebe reaponta localmente, sem registrar mudança, as referências para o que ficou (o de menor `uid`). Juntado nunca volta. Um tópico juntado em destinos diferentes em dois aparelhos junta também o destino que perdeu no que venceu; dois juntados um no outro viram um tópico novo de `uid` derivado. Vale para nomes iguais sem distinguir maiúsculas e para o "juntar" da tela | FR-5. Reapontar sem registrar não pisa em edições do card feitas no outro lado |
| ADR-6 | A troca é aplicada inteira numa transação; se alguma referência não puder ser resolvida, nada é aplicado e o cursor do par volta ao começo | FR-7. A próxima troca junta o estado inteiro |
| ADR-7 | O que chega guarda carimbo e aparelho de origem e ganha `seq` local novo; a exportação para um par deixa de fora o que veio dele. O relógio local nunca fica atrás do que recebeu | FR-1, FR-8: três aparelhos sem eco |
| ADR-8 | Cada banco tem uma identidade de registro (`log_id`) com o dono. Dono diferente, backup importado ou cópia recebida geram outra, e os cursores se perdem; um cursor adiante do `seq` do par também | FR-9. Restaurar à mão uma cópia antiga do arquivo, depois de ele ter crescido de novo, não é detectado |
| ADR-9 | Aparelho sem o workspace recebe a cópia inteira e guarda de onde ela nasceu, para o par não pedir tudo de volta. Dois que já o têm, sem cursor, fundem o estado inteiro a partir da cópia inteira baixada | FR-9; reaproveita o snapshot e evita uma mensagem enorme |
| ADR-10 | Protocolo 2: `workspaces` informa `logId`, `lastSeq` e a revisão do formato; `changes` devolve o que veio depois de um `seq`; `result` informa ao outro lado se deu certo. Formato diferente é recusado. Saem o vetor de versões e os conflitos | FR-17, FR-15. App com protocolo 1 não troca mais [mem: M-41] |
| ADR-11 | A aplicação usa a mesma conexão e a mesma trava de escrita do workspace aberto | FR-12; uma gravação da pessoa espera, não falha |
| ADR-12 | Antes de aplicar uma troca que atinge linha existente, `VACUUM INTO` em `sync-backups/` (5 mais recentes) | FR-11 |
| ADR-13 | Revisão recebida sem aparelho é gravada com o aparelho vazio (`''`), que não conta como local e se compara como nulo | FR-4 |
| ADR-14 | Limpeza: material ou conversa apagados cujo apagamento todos os pares ligados ao workspace já viram têm o texto esvaziado, sem registrar mudança | FR-13. Seguro porque apagar vence: a linha nunca volta a ser lida |
| ADR-15 | Histórico em `<dados>/sync/history.json`: 200 entradas, até 100 nomes por tipo em cada uma. Quem envia grava "sem confirmação" e completa com o `result` | FR-15, FR-16 |
| ADR-16 | O par informa a hora dele; diferença de mais de 5 minutos, ou carimbo recebido mais de 5 minutos à frente do relógio local, recusa a troca antes de aplicar. Com os dois relógios de acordo, linhas de `change` e `writer.last_stamp` à frente deles são baixadas para a hora atual antes de exportar | FR-18. Como a fusão já nasce com a recusa, um carimbo adiantado não sai do aparelho que o criou, e baixá-lo ali não diverge dos outros. Vale também para um carimbo que viesse de terceiro |

### Dados novos

| Onde | O quê | Viaja? |
|---|---|---|
| `topic.merged_into` | `uid` do tópico que ficou | sim |
| `sync_log` | `log_id`, dono, origem da cópia | não |
| `sync_peer` | por aparelho: `log_id` do par, até onde li, até onde ele me leu | não |
| `sync_discarded` | entidade, `uid`, linha substituída, carimbo, aparelho, quando | não |

O planejamento ganha as três tabelas locais (`planning/0002`).

### A troca

```mermaid
sequenceDiagram
  participant A as Quem comeca
  participant B as Par
  A->>B: workspaces
  B-->>A: logId, lastSeq, formato
  alt sem cursor valido
    A->>B: copia inteira
    A->>A: funde o estado inteiro
  else
    A->>B: changes desde o cursor
    B-->>A: mudancas, ate onde
    A->>A: baixa imagens, copia, funde numa transacao
  end
  A->>B: result
  A->>B: pull-request, se A tem algo que B nao viu
  B->>A: o mesmo, no outro sentido
```

### Assumptions & open questions

- ASSUMPTION A-5: no planejamento, apagar vence em assunto, raia, tarefa e marcador (extensão de D-5). Categoria e tag
  de uma tarefa se marcam e desmarcam, então vale a mais recente.
- ASSUMPTION A-6: o identificador do workspace (`sync.workspace_id`) continua como hoje, inclusive num backup
  importado como segundo workspace no mesmo aparelho.

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 motor de fusao"] --> U2["UNIT-2 topicos e convergencia"] --> U3["UNIT-3 troca no app"] --> U4["UNIT-4 historico"] --> U5["UNIT-5 limpeza"] --> U6["UNIT-6 planejamento"]
```

| Unit | Entrega | Requisitos | ADRs |
|---|---|---|---|
| UNIT-1 (esqueleto) | Migração `0012`; exportar e fundir o workspace entre dois bancos, com tradução de referências, regras de apagar, perdedoras e cursores | FR-1 a FR-4, FR-6, FR-7, FR-8; NFR-3 | 1 a 4, 6, 7, 13 |
| UNIT-2 | Tópicos de mesmo nome e juntados; sequências aleatórias com dois e três aparelhos; varredura larga; medidas | FR-5; NFR-1, NFR-2, NFR-5 | 5 |
| UNIT-3 | Protocolo 2, primeiro envio, imagens, cópia antes, proteção do relógio, app ligado na fusão, conflito removido, contrato do protocolo | FR-9 a FR-12, FR-17, FR-18; NFR-4 | 8 a 12, 16 |
| UNIT-4 | Registro e tela do histórico | FR-15, FR-16; NFR-7 | 15 |
| UNIT-5 | Esvaziar o conteúdo apagado | FR-13 | 14 |
| UNIT-6 | Planejamento na troca | FR-14 | 1, 3, 8 |

### Assumptions & open questions

- Nenhuma além das de 2.6.
