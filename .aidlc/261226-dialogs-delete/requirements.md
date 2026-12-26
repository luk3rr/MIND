# Requisitos — diálogos, confirmações e apagar

## Original request

(Intenção reescrita, M-19.) Frente 1 dos ajustes de consistência de usabilidade levantados na 1.16.0: INC-4, INC-5,
INC-6, INC-7, INC-18 e INC-27. O INC-3 (Esc) saiu desta frente e é feito em outro intent.

## Requisitos funcionais

- FR-1 Enter, e "concluído" no teclado de toque, confirma diálogos e linhas de um só campo; não confirma o que
  destrói nem vale para texto que vai ao modelo (M-17). (INC-4)
- FR-2 Só pede confirmação o que não tem volta: descartar itens deixa de confirmar; remover a chave de API passa a
  confirmar. (INC-5, D-2)
- FR-3 Um único botão destrutivo em `ui/controls`, no que abre a confirmação e no que confirma. (INC-6)
- FR-4 "Apagar" destrói, "Remover" tira de um lugar, "Descartar" é para itens; os "Excluir" viram "Apagar".
  (INC-7, D-3)
- FR-5 "Fechar" em texto; a ação destrutiva de um rodapé fica isolada à esquerda. (INC-18)
- FR-6 "O que ajustar" é uma caixa de várias linhas. (INC-27)

## Decisões (conservadoras, a rever pelo dono)

- "Limpar histórico" (chat), "Esquecer" (aparelho) e "Remover chave" mantêm o verbo; o relatório só pedia trocar
  "Excluir".
- "Remover deste aparelho" continua confirmando, mesmo quando outro aparelho tem a cópia (pode estar fora de alcance).
- Apagar workspace continua só no botão, mesmo com o nome digitado.
- Descartar rascunho proposto pelo modelo (ainda não salvo) fica como está.
