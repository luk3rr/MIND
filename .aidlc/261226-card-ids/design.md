# Design — IDs nos cards do quadro

## Dados (`planning.db`, migração 0003)

| Coluna | Conteúdo |
|---|---|
| `subject.prefix` | texto, vazio = sem IDs |
| `task.number` | texto com o número dentro do quadro, vazio = sem número |
| `task.former_numbers` | `uidDoAssunto:número` separados por espaço (quadros anteriores) |

O ID não é gravado: é `prefix` do assunto + `-` + `number` da tarefa. Por isso trocar o prefixo não reescreve cards.

## Regra única de numeração

Uma função pura em `core/planning` recebe as linhas e devolve o que precisa ser escrito:

1. prefixo repetido entre assuntos não apagados: fica o assunto criado primeiro, os outros são limpos;
2. número repetido no mesmo assunto: fica o card vivo e criado primeiro; os outros vivos ganham o próximo;
3. card vivo sem número em assunto com prefixo ganha o próximo (ordem: criação, posição, uid).

"Próximo" é o maior número já usado no assunto (em `number` de qualquer linha e em `former_numbers`) mais um.

Ela roda dentro da transação de toda escrita do planejamento e depois de aplicar um lote da sincronização. Como depende
só das linhas, dois aparelhos com os mesmos dados escrevem os mesmos valores.

```mermaid
flowchart LR
  A[PC cria PORT-33] --> S[sincronização]
  B[Tablet cria PORT-33] --> S
  S --> M[funde as linhas] --> R[regra de numeração] --> C[criado primeiro: PORT-33\noutro: PORT-34]
```

## ADRs

- ADR-1 Numeração otimista no aparelho, com acerto determinístico na sincronização (escolha do dono).
- ADR-2 Protocolo 8 e nova revisão do esquema do planejamento; o outro lado desatualizado é recusado com mensagem.
- Limitação: o acerto reescreve a linha do card renumerado; uma edição do mesmo card feita no outro aparelho no mesmo
  intervalo pode perder para essa escrita (fica em versões substituídas).

## Interface

Componente único para o título com ID. Botão no cabeçalho do quadro ("Definir prefixo" ou "Prefixo: PORT") abre um
diálogo com o campo, o erro de validação e a prévia do intervalo de IDs.

## MCP

`set_plan_subject_prefix(subjectUid, prefix)`; `id` nas tarefas e `prefix` nos assuntos; `taskUid`, `parentUid`,
`afterTaskUid`, `beforeTaskUid` e `taskUids` aceitam ID; `list_plan_tasks` ganha `prefix`.
