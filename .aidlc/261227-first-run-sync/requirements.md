# Requirements — first-run-sync

## Original request
Numa instalação nova do MIND, a configuração de sincronização para conectar o aparelho só aparece depois de criar um
workspace. Ela deve ser acessível na tela inicial.

## O que o app faz hoje (instalação nova)
1. Tela "Pasta de dados" (caminho da pasta, "Abrir"); com a pasta vazia, "Começar do zero nesta pasta".
2. Lista de workspaces vazia, com seis botões numa linha que não quebra: Novo workspace, Importar backup, Backup das
   coleções…, Trocar de pasta, Acervo, Dispositivos.
3. A 800 dp de largura (tablet em pé, janela estreita) "Acervo" e "Dispositivos" ficam com largura zero. Só dentro de
   um workspace o menu leva a Dispositivos.

A sincronização em si não depende de workspace: depende da pasta de dados marcada como do app (banco `app.db` e marcador),
criada por "Começar do zero". As telas de sincronização já abrem sobre a lista vazia.

## Requisitos
- RF-1 A primeira tela de uma instalação nova oferece "Sincronizar com outro aparelho", no PC e no tablet, sem workspace.
- RF-2 Esse caminho cria a pasta e os bancos, liga a sincronização, pareia (QR, aparelho achado na rede ou código e
  endereço) e traz os workspaces; depois o app abre normalmente.
- RF-3 Todos os botões da lista de workspaces aparecem em qualquer largura.
- RF-4 Erros claros: sem rede, nenhum aparelho achado, pareamento recusado ou código vencido.
- RNF-1 Sem mudança no protocolo de sincronização (8) nem no formato do banco.
- RNF-2 M-38: a porta só abre por ação da pessoa.

## Decisões do dono (2026-12-27)
- D-1: entra tudo do mockup; o texto dos botões não pode quebrar no meio da palavra (os botões passam de linha inteiros).
- D-2: na tela de conectar, avisar que um workspace de mesmo nome chega como "Nome (2)" quando já há workspace aqui.
- D-3: sair da tela de conectar sem parear desliga a sincronização que ela ligou.
