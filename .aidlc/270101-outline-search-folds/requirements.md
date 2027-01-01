# Requisitos: busca e seções recolhíveis no Índice do leitor

## Original request

"Quero melhorar a navegação pelo índice. Quero uma barra sutil de busca, e também poder minimizar seções aninhadas com
subtópicos." Acompanha uma captura do painel Índice do leitor de PDF (abas "Índice" e "Páginas", capítulos com o número
da página à direita, títulos longos cortados).

## Escopo

Painel "Índice" do leitor, que é um só para PDF, EPUB e MOBI. Fora: aba "Páginas", sincronização, banco, o núcleo.

## Requisitos funcionais

- FR-1: campo de busca discreto acima da lista; filtra pelo título sem diferenciar maiúsculas nem acentos.
- FR-2: a busca mantém os ancestrais das entradas que casam e destaca o trecho encontrado.
- FR-3: botão de limpar (e Esc) e o estado "Nenhum resultado.".
- FR-4: entradas com subtópicos têm controle de recolher e expandir, separado do toque que leva à página.
- FR-5: "Recolher tudo" e "Expandir tudo", só quando há o que recolher.
- FR-6: a seção da página atual fica sempre indicada: se a entrada está recolhida, o destaque vai para o ancestral visível.
- FR-7: com busca, o caminho até cada resultado aparece aberto; limpar devolve o recolhimento anterior.

## Requisitos não funcionais

- NFR-1: PDF, EPUB e MOBI iguais; PC, tablet e celular (1000, 800 e 380 dp), alvos de toque de `TOUCH_TARGET`.
- NFR-2: busca e recolhimento só em memória, enquanto o leitor está aberto; nada muda no protocolo nem no banco.
- NFR-3: digitar na busca não dispara os atalhos do leitor.
