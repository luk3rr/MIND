# Design: ordenar por nome e guardar a ordem

- `PlanSort.NAME` e `NAME_REVERSED` usam o `NaturalKey`; `inOrderOf` é estável, então empates ficam na ordem manual.
- A preferência usa o `SessionMemory` do aparelho (fora da pasta de dados; sem banco e sem sincronização), pelo nome do
  valor; `SessionMemory.chosen` devolve o padrão quando o nome não existe.
- Granularidade, uma por tela, aprovada pelo dono: `plan.sort` (quadro, Ciclo e Tarefas), `materials.order` (todos os
  workspaces, num `MaterialSorting` único do app) e `acervo.order` (já existia).
- Trocar o planejamento (restaurar um backup) limpa filtros e busca, mas não a ordem, que é preferência do aparelho.
