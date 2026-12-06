# 261206-reader-keys (leitor de PDF: modo de rolagem, zoom, teclas vim, abas)

Intent pequena, sem Inception completa, pedida pelo dono (item 44 da lista dele) e conduzida de madrugada com decisões delegadas.

## Escopo

- O modo de rolagem (por página ou contínuo) é uma preferência da pessoa, gravada para todos os PDFs (`SessionMemory`).
- Zoom e troca de modo mantêm o ponto da página que está na tela (sem saltar ao topo).
- Teclas do vim no leitor: j/k, h/l, gg/G, /, n/N; só quando não se digita; as teclas atuais continuam.
- Lista de páginas do painel só com o número; abas do painel no padrão do guia de estilo.

## Decisões tomadas sem o dono (delegadas, opção recomendada)

- D-1: Modo de rolagem global (todos os PDFs), não por PDF. Alternativa: por PDF. Motivo: é gosto da pessoa; mais simples.
- D-2: Zoom ancora o topo da área visível (a posição escala com o zoom). Alternativa: ancorar o centro.
- D-3: j/k rolam 120 dp com animação; no modo por página, no fim/início passam à página vizinha (k cai no fim dela).
- D-4: G vai ao fim da última página; gg ao início da primeira; h/l são página anterior/próxima.
- D-5: Sem diálogo de ajuda: a dica fica na faixa de baixo do leitor, só no PC (M-22).
- D-6: Mockup `mockups/reader-panel.html` seguido como aprovado por decisão delegada, não por aprovação individual.

## Ajustes depois da entrega (BL-54, item 51 do dono, 2026-12-06)

Quatro defeitos notados no uso das teclas e do zoom; processo enxuto, sem Inception nova, por uma branch própria (escolha do dono).

- D-7: Segurar j ou k rola a cada quadro a 900 dp/s (`KEY_SCROLL_SPEED`) até soltar; as repetições da tecla só mantêm a rolagem, não a reiniciam. Um toque curto continua sendo um passo de 120 dp (D-3). Em modo por página, ao chegar ao fim a rolagem para e passa uma página, como antes. Soltar a tecla ou perder o foco encerra.
- D-8: A tecla `/` só leva o foco à busca: o caractere digitado logo depois é descartado (`slashPending`, limpo ao soltar a tecla). Esc na busca devolve o foco ao leitor.
- D-9: Qualquer clique no leitor (PDF, botões, painel) devolve o foco ao leitor, sem consumir o clique; clicar no campo de busca ou de página o foca de novo. Os atalhos voltam a valer.
- D-10: O zoom reajusta a rolagem na mesma composição que muda o tamanho das páginas (novo estado de rolagem já com o deslocamento escalado), sem o passo posterior que deixava um quadro com a posição errada; a roda com Ctrl parte do zoom pedido, não do mostrado, para giros em sequência.
- Não provado: a suavidade percebida a olho no app real (o teste mede passos iguais por intervalo, não a fluidez da tela) e a roda do mouse física; a rolagem sem reinício não falhava no código anterior no teste simulado.
