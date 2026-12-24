# Requirements — board-card-drag

## Original request
(reescrita, M-19) Melhorar o quadro do plano: segurar um card e levá-lo de uma raia para outra, com animação. Origem:
BL-98.

## 1.1 Intent & stakeholders
Hoje só o mouse arrasta, o card não acompanha o ponteiro e a tarefa pula ao soltar. Usuário: quem estuda no PC (mouse)
e no tablet Android (dedo e S Pen). Sucesso: mudar a raia e a posição de um card vendo para onde ele vai.

### Assumptions & open questions
- Nenhuma.

## 1.4 Scope
Dentro: arrastar com mouse e S Pen; arrastar com o dedo após toque longo; card seguindo o ponteiro; posição livre
(mudar de raia e reordenar); assentar animado e voltar ao lugar; rolagem automática; o botão "Mover para" continua.
Fora (decisão do dono): Esc ou voltar cancelar o arraste; tratamento próprio ou opção de "reduzir movimento"; alça de
arrastar. Nada muda no banco, na sincronização nem no MCP.

### Assumptions & open questions
- Com as animações do Android desligadas, o Compose as encurta sozinho; não há código nem prova própria para isso.

## 2.3 Requirements (FR/NFR)
- FR-1: mouse e S Pen arrastam um card ao movê-lo além da folga de toque; clicar ou tocar continua abrindo a tarefa.
- FR-2: o dedo arrasta após o toque longo do sistema, com vibração; deslizar antes disso rola o quadro; um toque abre.
- FR-3: o card arrastado segue o ponteiro, levantado e com sombra; a raia sob ele é realçada.
- FR-4: um espaço do tamanho do card se abre onde ele vai cair, na mesma raia ou em outra.
- FR-5: ao soltar numa raia, o card assenta com animação e a tarefa passa à raia e posição; fora de uma raia, ou com o
  gesto cancelado, volta ao lugar e nada é gravado. Soltar onde estava não grava.
- FR-8: a área de soltar de cada raia desce até o fim da raia mais alta da mesma linha (decisão do dono, 2026-12-23).
- FR-6: perto do topo ou do fim da área visível, o quadro rola sozinho.
- FR-7: sem permissão de escrita nada é arrastado; o botão "Mover para" continua como está.
- NFR-1: só controles de `ui/controls` e cores do tema (M-35), nos dois temas.

### Assumptions & open questions
- Nenhuma.
