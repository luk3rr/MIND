# Design — list-consistency

- `BulkBar` e `BulkAction` (app) desenham a barra das três listas.
- `DataTable` ganha `onRow`: a linha com ação própria deixa a seta como o único controle de abrir.
- Tarefas reusa o arraste do quadro (`BoardDrag`, `dragsCards`, `CarriedCard`): cada coluna é vista como uma raia com o
  nome do estado; `BoardDrag.placed` decide o lugar (a ordem da lista vem de assunto, raia e posição) e recusa coluna
  sem raia daquele estado; o que se grava é `moveTask` para a primeira raia do estado no assunto do card.
- O arraste passa a ler o ponteiro na passada `Initial`, para uma lista rolável sob o card não tomar o movimento.
- Abaixo de 720 dp a lista é única e só "Mover para" move (BL-112).
- "Novo item" e "Importar planilha" continuam nas duas telas, pelo mesmo componente (escolha mais conservadora que
  tirar de uma delas).
