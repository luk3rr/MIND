# Tarefas — study-planning

## Comando de verificação

```
make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest
```

No fim (3.6) roda também `make check` (todos os testes, cobertura, build do desktop e do Android) e o CI da `main`.
Todo teste usa pastas temporárias com dados fictícios e as apaga (M-21).

## Bolts

| Bolt | Units | Pronto quando |
|---|---|---|
| B-1 | UNIT-1 | Num app real sobre pasta fictícia: criar assuntos, avançar, desfazer, fechar e reabrir sem perda; três bancos convergem no teste |
| B-2 | UNIT-2, UNIT-3 | Fila organizada e board utilizável |
| B-3 | UNIT-4, UNIT-5 | Todos os requisitos com prova; telas vistas nos dois temas, em largura estreita e com letra Grande |

Cada unit termina com o comando de verificação verde, commit explicado e CI verde antes do push seguinte.

## UNIT-1 — formato e faixa (esqueleto)

- [x] T-1.1 Migração `planning/0000` com tabelas, linhas fixas e gatilhos; `KnownMigrations.planning` — NFR-1; teste: banco novo, banco de versão desconhecida recusado
- [x] T-1.2 `rank` entre vizinhos — FR-2, FR-4; teste de unidade com inserções repetidas
- [x] T-1.3 `PlanningStore` e `SqlPlanningStore`: criação na primeira gravação, transação por ação, somente leitura — FR-1, NFR-6; testes: reabrir, falha no meio da escrita, `DELETE` recusado, registro de mudanças, três aparelhos convergem
- [x] T-1.4 Regras: criar assunto, avançar, desfazer, escolher o atual, "visto há" — FR-4, FR-5, FR-7, FR-9; testes com relógio fixo
- [x] T-1.5 `PlanningApi`; menu Plano, faixa, Ciclo mínimo com vazio, carregando, erro e somente leitura — FR-1, FR-5; testes de interface

## UNIT-2 — fila completa

- [x] T-2.1 Diálogo "Organizar fila": renomear, reordenar, apagar com a contagem de tarefas — FR-2
- [x] T-2.2 Concluir, devolver, fila acabada — FR-8
- [x] T-2.3 Recolher e abrir a faixa, lembrado no aparelho — FR-6
- [x] T-2.4 Ligar a um workspace e "Abrir workspace"; workspace apagado tira o atalho — FR-3

## UNIT-3 — board e raias

- [x] T-3.1 Raias: criar (três iniciais), renomear, estado, reordenar, apagar com destino, mínimo de uma — FR-11
- [x] T-3.2 Tarefas: criar, editar, apagar, mover por botão e por arrastar — FR-12
- [x] T-3.3 Board do assunto, aberto pela faixa e pelo Ciclo — FR-10

## UNIT-4 — detalhes da tarefa

- [x] T-4.1 Marcadores e o diálogo de marcadores — FR-13
- [x] T-4.2 Onde parei e o que revisar (várias linhas, Enter quebra a linha); marcar como revisada com desfazer — FR-14, FR-16
- [x] T-4.3 Tags e prazo, com o vencido destacado — FR-15
- [x] T-4.4 Tarefa pai com um nível e contagem de filhas — FR-17

## UNIT-5 — visão global

- [x] T-5.1 Visão do ciclo com progresso e concluídos — FR-18
- [x] T-5.2 Todas as tarefas por estado — FR-19
- [x] T-5.3 Filtros combinados e "Limpar filtros" — FR-20
- [x] T-5.4 Teste de desempenho (30 assuntos, 500 tarefas, menos de 1 s); largura estreita, dois temas, letra Grande — NFR-3, NFR-4, NFR-5
- [x] T-5.5 Documentação: guia de estilo (se surgir componente), codekb de dados e backlog

## UNIT-6 — mudanças do gate final (D-20)

- [x] T-6.1 Migração `planning/0001` e a descrição no lugar das duas anotações — FR-14; teste: banco anterior, os textos viram a descrição
- [x] T-6.2 Retirar a revisão pendente — FR-16 retirado, FR-20
- [x] T-6.3 `DateField` e o prazo pelo calendário — FR-15; testes das contas do mês e de interface
- [x] T-6.4 Guia de estilo, requisitos e desenho
- [x] T-6.5 Marcadores apresentados como categorias; o cartão mostra só as da tarefa — FR-13; testes de interface
- [x] T-6.6 Cartão sem a descrição — FR-14; teste de interface
