# Requisitos — kmp-review

## Original request
Seguir com o que dá para fazer sem o tablet. Segunda fatia da R6a: a revisão de itens no app novo, sem rede e sem IA: listar os itens de uma geração, ver um item com o trecho de origem, aprovar, descartar, aprovar todos, editar o texto, trazer de volta e agir em lote. Origem: R6 em `.aidlc/roadmap.md`; escopo da edição combinado com o autor (texto agora, imagens depois).

## Intenção e medidas
O app novo estuda e pratica itens, mas não revisa os rascunhos que a geração deixa. Esta fatia traz a revisão.

**Canais (9).** `review:list`, `review:get`, `review:approve`, `review:discard`, `review:approveAll`, `review:edit` (sem o campo `images`), `review:discardApproved`, `review:restore`, `items:bulk`.

Fora: editar ou trocar as imagens de um item (a edição devolve `VALIDATION_ERROR` se vier `images`), `generation:*`, `items:create` e `source:resolve` (próxima intent), imagens (R6c).

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Os 9 canais dão as mesmas respostas e gravam as mesmas linhas (inclusive os contadores da geração) que o TypeScript | fixtures gravadas pelos handlers reais e repetidas no Kotlin |
| SM-2 | O banco gravado abre no núcleo do Electron | `reopen.ts` |
| SM-3 | A tela Revisão lista os rascunhos de uma geração e deixa aprovar, descartar, editar e agir em lote, só gravando em pasta marcada | testes de tela e aprovação visual |

## Requisitos
- FR-1: `review:list` devolve a geração, seus itens (filtro por status) e as contagens de rascunho, aprovado e descartado.
- FR-2: aprovar e descartar só valem para rascunhos; o resto conta como ignorado; os contadores da geração acompanham.
- FR-3: editar muda frente, verso, tópico e, em questão, alternativas (mesmas letras) e resposta, com as mesmas mensagens de erro; item descartado não edita; sem mudança de texto o item não vira "editado".
- FR-4: descartar um aprovado e restaurar um descartado seguem as regras do TypeScript (restaurar rascunho desconta o contador).
- FR-5: `items:bulk` aplica tópico, descartar, restaurar ou aprovar a muitos itens, contando os mudados e os ignorados.
- FR-6: `review:get` devolve o texto do trecho de origem quando existe; `pdfSource` aparece quando o trecho é de um PDF.
- NFR-1: só modelo, núcleo e interface; sem TypeScript novo no app.
