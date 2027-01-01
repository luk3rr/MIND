# Requisitos: largura ajustável do painel lateral do leitor

## Original request

Poder alargar o painel do Índice e das Páginas clicando na borda e arrastando (pedido reescrito, M-19).

## Escopo

Painel lateral do leitor (abas "Índice" e "Páginas"), o mesmo para PDF, EPUB e MOBI. Também o painel de Coleções.
Fora: sincronização e banco.

## Requisitos funcionais

- FR-1: arrastar a borda do painel alarga e estreita, nas duas abas, com o painel ao lado ou como gaveta.
- FR-2: cursor de redimensionar no PC; no toque, uma alça visível e mais larga.
- FR-3: limites: mínimo de 200 dp; máximo de 600 dp e nunca mais que metade da tela (ao lado) ou que o que deixa a
  alça e uma faixa para fechar (gaveta).
- FR-4: duplo clique ou toque na alça volta à largura padrão (230 dp).
- FR-5: a largura é lembrada no aparelho, entre aberturas e entre livros.
- FR-6: pelo teclado, a alça em foco anda com ← e → e volta ao padrão com Enter.

- FR-7: a aba "Páginas" mostra uma miniatura de cada página com o número; quanto mais largo o painel, maiores ou em
  mais colunas.
- FR-8: a aba "Páginas" tem uma barra de rolagem rápida que se arrasta com mouse ou dedo.
- FR-9: o painel de Coleções (tela Workspaces) também se alarga pela borda, com largura própria.

## Requisitos não funcionais

- NFR-1: PC, tablet e celular (1000, 800 e 380 dp).
- NFR-2: preferência local; nada sincroniza.
