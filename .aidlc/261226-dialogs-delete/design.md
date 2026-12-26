# Design — diálogos, confirmações e apagar

- `DangerButton(confirm, danger)` em `controls/Buttons.kt`: `confirm` preenche com `danger`; `danger = false` deixa o
  botão principal comum, para os diálogos em que a mesma confirmação às vezes não destrói nada.
- `DialogFooter` em `controls`: usado no diálogo da tarefa, o único com ação destrutiva no rodapé.
- `OutlinedTextField(onConfirm)`: intercepta Enter e Enter numérico e define a ação "concluído" do teclado de toque.
