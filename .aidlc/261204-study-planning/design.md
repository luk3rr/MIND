# Desenho — study-planning

> **Situação: mockups aprovados pelo dono em 2026-12-04.** O desenho técnico fica para depois (OQ-1).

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
| Tarefa              | Diálogo com raia, marcadores, onde parei, o que revisar, tags, prazo e tarefa pai | FR-12 a FR-17 |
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
- Cor nunca é o único sinal: o atual diz "atual", a revisão e o prazo têm texto.

### Assumptions & open questions

- Fora do Plano (por exemplo, em Hoje) a faixa não aparece (D-9).
