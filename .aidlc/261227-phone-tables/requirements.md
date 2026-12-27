# Requirements — phone-tables

Objetivo: texto legível em tela de celular. Origem: defeito relatado pelo dono em 2026-12-27: em Biblioteca > Itens, o
enunciado ficava numa coluna de cerca de 48 dp e quebrava no meio das palavras.

Causa: o `DataTable` descontava toda a falta de largura das colunas que crescem, que são as de texto; caixa, situação e
botões não cediam.

## Requisitos
- RF-1 Abaixo de 600 dp, quando as colunas principais não cabem, a linha vira duas camadas: o texto em cima e o resto
  embaixo. Vale para todas as tabelas. Acima disso nada muda.
- RF-2 Nos Itens: texto em até duas linhas, com reticências; embaixo a situação e "Mais", com "Editar" dentro dele
  (layout escolhido pelo dono em 2026-12-27). Tocar na linha continua editando; a seleção em lote continua.
- RF-3 Corrigir os outros apertos vistos no celular: números de Hoje e Estatísticas, linha de ações das Questões,
  botões de Workspaces e cabeçalho de Dispositivos.
