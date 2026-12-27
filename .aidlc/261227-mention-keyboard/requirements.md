# Requirements — mention-keyboard

Objetivo: a lista do `@` nunca cobre o teclado na tela. Origem: defeito relatado pelo dono em 2026-12-27: no tablet, ao
digitar uma menção, a lista abria para baixo, sobre o teclado, e impedia a digitação.

Causa: a lista é um popup que não toma o foco; no Android ele é desenhado por cima do teclado, e era posto sempre sob o
cursor, sem considerar a área livre. O diálogo do card usa `adjust=pan`, então a janela inteira continua sob o teclado.

## Requisitos
- RF-1 A lista fica dentro da área visível (sem o teclado e as barras do sistema): sob o cursor quando cabe, senão do
  lado com mais espaço, com a altura limitada e rolagem.
- RF-2 Continua escolhível por toque com o teclado aberto e se reposiciona quando o teclado abre ou fecha.
- RF-3 No PC o comportamento é o mesmo de antes, agora também sem sair da janela.

## Limites
- O menu da menção (tocar nela) não mudou: ele toma o foco e o teclado fecha.
- O rodapé do diálogo expandido atrás do teclado é outra causa (BL-116).
