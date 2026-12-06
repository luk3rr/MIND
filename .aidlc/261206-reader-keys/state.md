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
