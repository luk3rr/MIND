# Requirements — phone-band-discard

Origem: validação do dono na 1.18.0 no celular (384×832 dp, 450 dpi).

## Problema
- Faixa do Plano: recolhida ocupava quase a mesma altura da aberta (cerca de 125 dp), porque "depois: …" e os botões
  quebravam em várias linhas.
- "Descartar" no Estudar fica ao alcance do dedo e um toque por engano tirava o item da fila na hora.

## Decisões do dono
- D-1: todo "Descartar" de item confirma num diálogo (Estudar Cards e Questões, Itens, Revisão e lote). Revoga o trecho
  da decisão D-2 da intent ui-consistency que dispensava a confirmação do descarte; o resto da D-2 continua.
- D-2: faixa recolhida como no mockup (`mockups/proposta.html`): uma linha de 48 dp; no celular só o assunto atual com
  reticências; a partir de 600 dp também "depois: …" na mesma linha. A faixa aberta não muda.

## Requisitos
- RF-1 Um diálogo único (`DiscardDialog`) para todos os pontos de descarte; cancelar, Esc e voltar não descartam.
- RF-2 O diálogo diz que o histórico fica e onde restaurar (Itens, situação "Descartados").
- RF-3 Faixa recolhida numa linha, sem quebrar em nenhuma largura ou tamanho de letra.
- RF-4 Sem mudança de banco nem de sincronização.

Fora do escopo: cabeçalho fixo e paisagem (CEL-1, CEL-2), que aguardam decisão do dono. Os "Descartar" de rascunhos e
propostas ainda não salvos (geração a partir de trecho, sugestão do modelo na edição) não são itens e seguem como estão.
