# Requirements — accuracy-bar-ai-notice

Objetivo: corrigir a barra de acerto desalinhada no celular e deixar o aviso do provedor de IA ser adiado (feedback do
dono na validação da 1.18.0 no celular).

## Requisitos
- RF-1 O acerto é desenhado numa linha só: barra e percentual lado a lado na coluna; na linha empilhada do celular, o
  nome da coluna, a barra na largura que sobra e o percentual. Vale para todas as tabelas com acerto e para a "Parte" do
  tempo estudado.
- RF-2 O aviso "Configure o provedor de IA…" tem "Configurar depois", que o tira de todas as telas até o app ser aberto
  de novo, no celular, no tablet e no PC. Nada é gravado nem sincronizado.
- RF-3 Gerar e Chat, quando o pedido é recusado por falta de chave ou de consentimento, mostram "Configurar" junto do
  erro.
- RF-4 Enquanto o aviso está oculto, Configurações diz isso e oferece "Mostrar o aviso".
- RF-5 Em tela estreita, "‹ Workspaces" e o cronômetro ficam na mesma linha, e o cronômetro dispensa "contando" /
  "pausado", que o botão ao lado já diz.

## Decisões
- O cabeçalho que rola junto do conteúdo (CEL-1 e CEL-2) continua fora: depende do item 144.
- O "Gerar com o modelo" do leitor e o ajuste de item pelo modelo mostram o erro sem o botão, porque estão em diálogos.
