# Design: métricas de leitura

## Componentes

```mermaid
flowchart LR
    R[Leitor de PDF e livro] -->|posição salva| P[Regra de avanço]
    P --> W[(workspace.db: page_progress)]
    P --> A[(acervo.db: book_progress)]
    T[Cronômetro: study_session e book_session] --> M[Métricas em core]
    W --> M
    A --> M
    C[Cards do Plano: menções] --> M
    M --> MCP[Ferramentas MCP somente leitura]
```

## Registro de páginas (U1)

- Ao salvar a posição: se `0 < nova - anterior <= 5`, as páginas `anterior .. nova-1` entram no dia; ao chegar ao fim, a última também. Primeira posição, volta e salto não contam.
- Uma linha por (material ou livro, dia de estudo, aparelho), com uid `<alvo>:<dia>:<aparelho>` e os intervalos de páginas em texto (`10-14,20-22`). Os intervalos existem só para não contar duas vezes no dia; não há consulta pelo conjunto exato. Na leitura, os intervalos de aparelhos diferentes no mesmo dia são unidos.
- Migrações `workspace/0019` e `acervo/0007`, vazias na conversão. Sincronização: duas entidades novas, vale o gravado por último, protocolo 12 para 13 (ou o próximo livre na `main`).
- EPUB e MOBI: a página é a da tela e muda com o tamanho do texto; é registrada, mas fica fora do ritmo em páginas/h.
- "Lido em": é o carimbo da última mudança da marca (`change.stamp`); carimbo 0 (conversão antiga) vira `null`. Chegar de novo ao fim de algo já lido não regrava a marca.

## Ferramentas MCP (U2 a U4)

| Ferramenta | Conteúdo |
|---|---|
| `reading_log` | Série diária bruta (FR-2) |
| `list_materials` | `readAt`, filtros `status` e `read` |
| `reading_pace` | Ritmo 7/14/28 dias, restantes e projeção por workspace (FR-4) |
| `card_progress` | Restantes, tempo e ritmo necessário por card (FR-4) |
| `study_time` | Dia, semana ou mês; fontes; sequência e meta (FR-5) |
| `due_reviews` | FR-6 |
| `study_accuracy` | FR-7 |

## Regras de cálculo

- Dia de estudo: vira às 4h locais. Semana: segunda a domingo.
- Páginas/h = páginas registradas / tempo de leitura dos mesmos alvos, só a partir do primeiro dia com registro; sem dados, `null`.
- Restante de um material: total menos o maior entre a última posição (menos 1) e a maior página registrada antes do fim (0 se lido; total inteiro se nunca aberto; desconhecido sem `pageCount`). Totais do workspace contam cada material uma vez.
- Card de Teoria: alvos são os materiais e livros citados, sempre o documento inteiro; a marca de página e qualquer intervalo escrito na descrição são ignorados. Card em coluna "feito" resta 0. Nos totais cada documento conta uma vez.
- Ritmo necessário: restantes / dias de hoje até a data-alvo (a data-alvo não conta).

## ADRs

| ID | Decisão | Motivo |
|---|---|---|
| ADR-1 | Resumo diário por aparelho, não um evento por virada de página | Pouco volume, sem conflito de sincronização, e o dia é a menor unidade pedida |
| ADR-2 | Vínculo com o card derivado das menções | Já existe, sem tela nova |
| ADR-3 | Métricas calculadas na leitura, sem cache | A regra pode mudar sem migrar dados |

## Unidades

U1 registro de páginas; U2 dados brutos no MCP; U3 ritmo, projeção e tempo; U4 revisões vencidas e acerto. Cada uma depende só de U1 (U3 também de U2).
