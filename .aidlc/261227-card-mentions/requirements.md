# Requirements — card-mentions

## Intenção
Na descrição de um card do quadro, poder ligar outros conteúdos do app digitando `@`: a lista filtra enquanto se digita e
diz o tipo de cada resultado. A menção aparece como `@Nome` com formatação própria, sobrevive a renomear e mover, fica
vermelha quando o alvo foi apagado, e um clique abre um menu pequeno com "Abrir" e outras ações. O servidor MCP passa a
pôr o material (e os outros alvos) no card por identificador, em vez de só citar o nome do arquivo.

## Decisões do dono (2026-12-27)
- D-1: alvos: materiais, livros do Acervo, cards do quadro e assuntos do Plano (itens de estudo e tópicos ficam fora).
- D-2: materiais de todos os workspaces, com o nome de cada um; o workspace ligado ao assunto do card vem primeiro.
- D-3: no modo Texto a menção aparece só como `@Nome`, em bloco único (cursor pula, Backspace apaga inteira).
- D-4: o menu tem "Abrir" e, no PC para PDF, "Abrir em nova janela". A menção quebrada oferece "Remover menção".

## Requisitos funcionais
- FR-1 Digitar `@` no início ou depois de espaço/pontuação abre a lista; o texto seguinte filtra (sem diferenciar
  maiúsculas e acentos; acha card por ID). Cada linha diz o tipo, o nome e de onde é. Setas, Enter/Tab, clique e toque
  inserem; Esc fecha só a lista.
- FR-2 A menção é guardada por identificador estável no Markdown; renomear ou mover não quebra; mostra o nome atual.
- FR-3 Alvo apagado ou ausente neste aparelho: vermelho, texto preservado, menu com aviso e "Remover menção".
- FR-4 Alvo que existe mas não pode ser lido (workspace de versão anterior) não é marcado como quebrado.
- FR-5 Clique/toque na menção abre o menu no ponteiro (mesmo componente dos menus "Mais").
- FR-6 O MCP busca alvos, insere menções pelo identificador e mostra as menções de um card de forma legível.

## Não funcionais
- NFR-1 Sem mudança de banco nem de protocolo de sincronização (8).
- NFR-2 Funciona no PC (teclado e mouse) e no tablet (toque).
