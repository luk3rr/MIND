# Design — context-menus

- `controls/ContextMenu.kt`: `ContextMenuArea` observa o ponteiro antes do conteúdo. Botão direito abre na hora; dedo ou
  caneta parados pelo tempo do toque longo abrem também (desligável). O resto do gesto é consumido, então o clique de
  baixo não dispara. O menu é ancorado onde se pressionou.
- O `ActionMenu` de dentro da área registra as ações nela; assim toda linha de `DataTable` e todo `CoverCard` ganham o
  menu de contexto sem código na tela. Cartão de workspace e aba do leitor, sem `ActionMenu`, passam a lista.
- `app/CoverCard.kt`: cartão comum de material e livro. `app/DetailsDialog.kt`: "Detalhes" comum, `Fact` e `EmptyState`.
- A ordem dos Materiais vira `Chooser` (lista à vista, INC-14); o Acervo usa o mesmo controle.
- Nenhuma mudança de esquema, de núcleo ou de sincronização.

## Decisões
- "Mais recentes na pasta" virou "Mais recentes" e o Acervo ganhou "Nome (Z a A)"; "Aberto por último" fica só no
  Acervo, porque os materiais não guardam essa data.
- O filtro por nome do Acervo continua sempre visível e com o mesmo texto (D-4 pede só ordem e rótulos).
- Num menu aberto por "Mover para", o título "Mover para" aparece sobre as raias.
