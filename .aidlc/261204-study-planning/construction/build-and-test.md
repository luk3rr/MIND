# Build e teste — study-planning (3.6)

Data: 2026-12-04. Código: `a81381f` a `8de7784` (o desenho está em `b2f7db8`).

## Resultado

| O quê | Resultado |
|---|---|
| `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` e `koverVerify` | Verde na UNIT-5 |
| `make check` (cabeçalhos, estilo de tela, Spotless, detekt, todos os testes, cobertura, build do desktop e APK de debug) | Verde em `86fb0a0` |
| CI da `main` | UNIT-1 47448130435, UNIT-2 47449987656, UNIT-3 47451890092, UNIT-4 47453667844, UNIT-5 47456150714; ajustes do gate: `703ce4d` 47460746813, `05f3856` 47463205902, `8de7784` 47464199897 |
| App empacotado em tela virtual sobre pasta fictícia | Cada unit conferida; na última, dois temas, letra Grande e janela estreita |

Testes novos do planejamento: 44 no core, 11 nos dados (SQLite real em pasta temporária) e 33 de interface.

## Mudanças do gate final (UNIT-6, D-20)

Descrição única no lugar de "onde parei" e "o que revisar", sem revisão pendente, e prazo por calendário. Verificado
com `make quality`, testes de core, data e ui, `koverVerify` e o app empacotado: um `planning.db` fictício no formato
anterior abriu com os textos juntos na descrição; calendário e prazo vistos nos temas claro e escuro e em janela
estreita.

Depois (D-21), os marcadores passaram a se chamar categorias e o cartão mostra só as da tarefa, e (D-22) o cartão deixou de mostrar a descrição.

## Requisitos e prova

| Requisito | Prova |
|---|---|
| FR-1 planejamento único | `planning.db` na raiz da pasta de dados; testes de dados: aparece na primeira gravação e não toca os outros bancos, sobrevive a fechar o app |
| FR-2 a FR-4, FR-7 a FR-9 fila | `PlanningServiceTest`, `PlanningScreensTest`; app (UNIT-1 e UNIT-2) |
| FR-5, FR-6 faixa | `PlanningScreensTest` (só nas telas do planejamento, recolhida em uma linha); app |
| FR-10 a FR-12 board, raias e tarefas | `BoardServiceTest`, `BoardScreensTest`; app (arrastar com o mouse, botão "Mover para") |
| FR-13 a FR-15, FR-17 detalhes | `DetailServiceTest`, `CalendarMonthTest`, `TaskDetailsScreensTest`, migração em `PlanningTest`; app (UNIT-4 e UNIT-6) |
| FR-18 a FR-20 visão global e filtros | `PlanFiltersTest`, `PlanOverviewTest`; app (UNIT-5) |
| NFR-1 dados do usuário | Banco na pasta de dados; versão mais nova recusada sem alteração; versão antiga só atualiza para gravar |
| NFR-2 privacidade | O código do planejamento não usa rede nem modelo; nenhuma porta nova |
| NFR-3 guia de estilo | `scripts/check-ui-style.sh`; dois temas e letra Grande no app |
| NFR-4 plataformas | Testes em largura estreita; o dedo rola e não arrasta; toda ação tem botão |
| NFR-5 desempenho | 30 assuntos e 500 tarefas: abrir, filtrar e mudar em menos de 1 s (dados) e abrir e filtrar em menos de 1 s (interface) |
| NFR-6 integridade | Falha no meio de uma ação não deixa nada gravado |
| Formato para sincronização (D-17) | `DELETE` recusado nas linhas sincronizadas, mudanças registradas em ordem mesmo com o relógio voltando, três bancos convergem no teste |

## Acréscimos ao mockup

"‹ Ciclo" no quadro do assunto; campo "Nova raia" e confirmação ao apagar raia; menu "Mover para" no cartão;
confirmação ao apagar categoria; trocar o assunto no diálogo da tarefa tira a tarefa pai.

## Sem prova

- Nada foi rodado em aparelho Android: o APK compila, e o toque só foi provado em teste de interface.
- No Windows, só o CI.
- A troca entre aparelhos não existe: o teste de convergência aplica as linhas entre bancos e prova o formato, não a
  sincronização (BL-42).
- O planejamento não tem backup (D-18, BL-43).

## Limites conhecidos

- Não há reordenação manual de tarefas dentro da raia (A-4).
- O desfazer do avanço vale até fechar o app (A-5).
