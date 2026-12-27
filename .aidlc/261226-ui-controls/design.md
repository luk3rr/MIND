# Design — ui-controls

- `SegmentedChoice` (em `controls/Segmented.kt`): `Segmented` sobre valores em vez de posições; mantém as tags de
  teste dos chips que substitui e a semântica de selecionado.
- Escolhas longas ou que crescem usam o `Chooser` que já existe (busca a partir de 9 opções).
- Decisões tomadas sem o dono (conservadoras):
  - Filtro por papel dos trechos: caixa de escolha, e não segmentos, porque são 10 opções.
  - "Estudar agora" é a ação principal do Hoje; o cronômetro fica secundário também quando é a única ação dele.
  - "Novo item" continua secundário no Estudar, no Praticar e no Caderno: a ação principal ali é estudar; nos Itens,
    onde criar é a ação da tela, continua principal.
  - Nos Materiais, "Buscar" fica secundário (Enter não muda) e continua principal na tela de resultados.
  - "Salvar" de cada proposta do gerar pela seleção fica secundário; "Gerar" é a ação do diálogo.
