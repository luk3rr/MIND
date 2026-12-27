# Requirements — button-labels

Objetivo: rótulo de botão sempre legível. Origem: defeito relatado pelo dono em 2026-12-27: em Estatísticas > Tempo >
"Últimos intervalos", o "Apagar" de cada linha quebrava em "Apaga" e "r".

Causa: a coluna de ação tinha largura fixa de 64dp; com o padding do botão sobravam cerca de 40dp, menos que a palavra
"Apagar", que substituiu "Excluir" em 261226-ui-consistency (D-3).

## Requisitos
- RF-1 Uma palavra de um rótulo de botão nunca quebra ao meio (guarda nos controles compartilhados).
- RF-2 A coluna de ações de uma tabela é ao menos tão larga quanto o botão em uma linha; cedem as outras colunas.
- RF-3 Vale para as demais tabelas com botões na linha: Gerar, progresso por material e Itens.

## Limites
- Rótulos longos fora de tabelas continuam podendo quebrar entre palavras.
