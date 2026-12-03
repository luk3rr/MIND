# Requisitos — kmp-item-fix

## Original request
Seguir até poder aposentar o TypeScript. Fatia: U1 da matriz de paridade — editar e descartar o item durante o estudo e a prática, como o `ItemActions` do Electron.

## Requisitos
- FR-1: no Estudar, com a resposta na tela, "Editar" abre o mesmo diálogo da Revisão; depois de salvar, o mesmo card volta como pergunta, com o texto novo. "Descartar" pede confirmação e passa ao próximo.
- FR-2: no Praticar, com a correção na tela, "Editar" atualiza o enunciado, as alternativas, o comentário e as imagens na sessão sem mudar a resposta dada; "Descartar" tira a questão da sessão e segue.
- FR-3: sem a correção (feedback no fim do bloco) ou numa pasta só de leitura, as ações não aparecem.
