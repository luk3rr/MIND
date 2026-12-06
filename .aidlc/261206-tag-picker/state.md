# 261206-tag-picker (seletor de tags reutilizável no editor de cartões do board)

Intent pequena, sem Inception completa, pedida pelo dono (item 47 da lista dele) e conduzida com decisões delegadas.

## Escopo

- No editor de cartões do planejamento, as tags já existentes no plano (as do filtro do board) aparecem para escolher com um clique e são sugeridas enquanto se digita (sem diferenciar maiúsculas, sem duplicar a tag no cartão).
- Sem mudança no banco: as sugestões saem de `PlanView.filterOptions().tags`.
- Componente comum `TagPicker` em `ui/controls`, para as tags dos materiais (item futuro) usarem o mesmo comportamento.

## Decisões tomadas sem o dono (delegadas, opção recomendada)

- D-1: Sugestões em lista abaixo do campo (inline, sem menu flutuante). Alternativa: menu suspenso. Motivo: mais simples, testável e igual no toque.
- D-2: Campo vazio mostra todas as tags existentes ainda não usadas no cartão, como botões; digitando, filtra por trecho (sem diferenciar maiúsculas), as que começam pelo texto primeiro.
- D-3: Enter adiciona a sugestão destacada (setas escolhem); sem sugestão destacada, adiciona o texto digitado. Ao adicionar um texto que só difere em maiúsculas de uma tag existente, vale a grafia existente.
- D-4: Teclas de letra só digitam no campo; nenhuma tecla do vim é tratada pelo componente. Setas e Enter são consumidas só com o campo focado.
- D-5: Mockup `mockups/tag-picker.html` seguido como aprovado por decisão delegada, não por aprovação individual.
- D-6: Guia de estilo ganha a linha do `TagPicker` (M-35).
