# Design — sync-format-conversion

## 2.1 Codebase analysis

Base: `.aidlc/codekb/MIND/`, o estudo `261203-sync-live-feasibility` e o formato do `planning.db`
(`261204-study-planning`). Linha de base: `main` em `f0e2f51`.

| Área | Como é hoje | O que muda | Onde |
|---|---|---|---|
| Identidade | Inteiros locais | Coluna `uid` | `data/migrations/workspace/` |
| Escrita | Todo caso de uso grava por `write { }` | Informa ao banco a hora e o aparelho | `data/.../SqlStores.kt` |
| Apagamentos | Material (trechos em cascata), tópico, estado do card, revisão, intervalo, chat, imagem | Marca | `SqlLibrary`, `SqlChat`, `SqlImageReads`, `*.sq` |
| Regravação | `INSERT OR REPLACE` em `card_state` e `meta` | Atualização que conserva a linha | `CardState.sq`, `Meta.sq` |
| Contagens de revisão | Somadas em `generation_run` | Fato no item, contagem na leitura | `SqlReview.kt` |
| Desfazer | A revisão de maior número local | Por horário, deste aparelho | `core/.../study/ReviewService.kt` |
| Migração | Aplicada ao abrir para gravar; também em snapshot recebido e backup importado | Cópia antes, ao abrir | `core/.../OpenWorkspaces.kt`, `BundledStoreFactory` |

### Assumptions & open questions

- Nenhuma.

## 2.6 Domain design

```mermaid
flowchart LR
  UI[Telas] --> API[Servicos do core]
  API -->|write| ST[SqlWritableWorkspaceStore]
  ST -->|hora e aparelho| W[(writer)]
  ST -->|grava e marca| T[(tabelas sincronizadas)]
  T -->|gatilhos| CH[(change)]
  ST -->|le| V[visoes live_*]
  V --> T
  OPEN[Abrir workspace] -->|copia| BK[format-backups]
  OPEN -->|migra| T
```

### ADRs

| ADR | Decisão | Motivo e consequência |
|---|---|---|
| ADR-1 | `uid` em texto nas tabelas de id inteiro, preenchido por gatilho em linha nova (aleatório, 128 bits). `card_state` se identifica pelo `uid` do item, `image` pelo hash, `meta` pela chave | O código de inserção não muda; ids locais continuam [study ADR-2] |
| ADR-2 | Linha que já existia ganha `uid` derivado do número local e de um dado imutável da própria linha (data de criação; no trecho, a do material; no tópico, o nome) | Cópias que já eram iguais convergem sem depender de qual converteu; linhas que divergiram não colidem [FR-2, study ADR-10] |
| ADR-3 | `change` (entidade, `uid`, `seq`, `stamp`, aparelho) e `writer`, como no `planning.db`; gatilhos só nas colunas que viajam. A conversão não gera mudanças: o primeiro envio entre dois aparelhos será a cópia inteira | Mesmo formato para a fusão nos dois bancos; três aparelhos: cada par pede depois do `seq` que já viu [study ADR-1, planning ADR-5] |
| ADR-4 | O identificador do aparelho que grava fica num arquivo `writer-id` na pasta de dados e é informado em toda transação | Um banco copiado de outro aparelho (snapshot, backup) passa a gravar como este. Copiar a pasta de dados inteira duplica o identificador, como já acontece com o da sincronização |
| ADR-5 | `deleted_at` nas tabelas que o app apaga (material, tópico, estado do card, revisão, intervalo, chat, imagem); gatilhos recusam `DELETE` em todas as sincronizadas | Condição 2 do estudo |
| ADR-6 | Apagar marca só a linha pedida. Trechos de material apagado e vínculos para o apagado são resolvidos na leitura, por visões `live_*`; um teste recusa leitura direta das tabelas marcáveis fora de uma lista | Reviver é desmarcar; somem os vínculos devolvidos, onde o estudo achou defeitos [planning ADR-4, D-4] |
| ADR-7 | O nome do tópico é único só entre os não apagados (índice parcial) | FR-6 |
| ADR-8 | O item guarda `review_approval` (`unedited` ou `edited`) e `review_discarded`; a contagem da geração é o que sobrou nas colunas antigas mais os fatos. A conversão transfere o que consegue atribuir a itens e deixa o resto nas colunas | Contagens iguais antes e depois, e novas revisões somam sem conflito [FR-7, FR-10] |
| ADR-9 | `review_log.device` diz onde a revisão foi feita (vazio nas antigas, que contam como deste aparelho); desfazer ordena por horário e não mexe na agenda se houver revisão posterior do card | FR-9 |
| ADR-10 | O gatilho da busca passa a reagir só ao texto; índices em `item (run_id, status)` e `review_log (item_id, reviewed_at)` | Study achado 1 e Medidas |
| ADR-11 | Antes de aplicar migração nova a um workspace existente, `VACUUM INTO` em `format-backups/`; falhou, não migra | D-7, FR-11 |
| ADR-12 | Os ajustes que viajam são os que têm gatilho em `meta`: estudo, prática, meta diária e `reader.lastPage.<uid do material>` | D-5, FR-8 |

### Dados

```mermaid
erDiagram
  material ||--o{ chunk : tem
  material ||--o{ generation_run : origina
  generation_run ||--o{ item : produz
  topic ||--o{ item : rotula
  item ||--o| card_state : agenda
  item ||--o{ review_log : historico
  change {
    text entity
    text uid
    int seq
    int stamp
    text device
  }
  writer {
    text device
    int now_ms
    int last_stamp
    int last_seq
  }
```

Fora do registro: `job`, `job_id` e `analysis_job_id`, `chunk_fts`, `chunk_embedding`, `_migrations`, `writer` e os
ajustes de aparelho.

### Para a intent de fusão

Ficam para ela: traduzir ids locais em `uid` na troca (inclusive nas citações do chat e em `origin_item_id`),
recalcular o `seq` depois de uma cópia inteira, resolver tópicos de mesmo nome e limpar as marcas.

### Assumptions & open questions

- ASSUMPTION A-3: os trechos nunca são apagados fora do apagamento do material (é o que o código faz hoje).
- ASSUMPTION A-4: a busca pode ordenar com leve diferença depois de um apagamento, porque o texto escondido ainda conta
  nas estatísticas do índice.

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 formato e conversao"] --> U2["UNIT-2 apagado por marca"] --> U3["UNIT-3 fatos e desfazer"]
```

| Unit | Entrega | Requisitos | ADRs |
|---|---|---|---|
| UNIT-1 (esqueleto) | Cópia antes, conversão com `uid`, registro de mudanças, aparelho, índices, gatilho da busca, ajustes que viajam | FR-1, FR-2, FR-3, FR-8, FR-10, FR-11, FR-12; NFR-3, NFR-4, NFR-5 | 1 a 4, 10 a 12 |
| UNIT-2 | Apagamento por marca e leituras | FR-4, FR-5, FR-6 | 5 a 7 |
| UNIT-3 | Fatos de aprovação, desfazer por horário, medidas sobre o workspace grande | FR-7, FR-9; NFR-1, NFR-2, NFR-6 | 8, 9 |

Cada unit tem a própria migração (`0009`, `0010`, `0011`): o que chega à `main` não é editado depois.

### Assumptions & open questions

- Nenhuma.
