# Requisitos: escala do leitor

## Original request
Correção urgente: no desktop Linux, dar o zoom máximo num PDF mostrava o diálogo "Error: scale out of range" e fechava o app; reabrir o mesmo PDF fechava de novo, porque o zoom ficou salvo.

## Intenção
Nenhum zoom que o leitor oferece pode fechar o app, e um PDF cujo zoom ficou salvo volta a abrir.

## Causa raiz
- `ReaderRenderInput` só aceita escala de 0,25 a 4,0; a tela pede `zoom × densidade` (piso próprio de 0,1, sem teto).
- Começou na v1.20.0 (`86da856`, que passou a derivar os limites do zoom do tamanho das páginas e removeu o teto de escala da tela). Presente na v1.21.0.
- Vale para materiais de workspace; livros do Acervo não passam por esse contrato.
- A exceção sai de um `LaunchedEffect`, e o tratamento padrão do Compose Desktop mostra o diálogo "Error" e fecha a janela.
- O zoom do material fica na lista de PDFs abertos, lembrada no aparelho, e volta como zoom inicial.

## Requisitos
- FR-1: o contrato aceita toda escala que a tela pode pedir; o limite de tamanho é o de megapixels da imagem final.
- FR-2: os limites de escala ficam num único lugar, no core.
- FR-3: falha ao ler ou desenhar um PDF vira mensagem na tela do leitor, sem fechar o app.
- FR-4: um zoom salvo fora dos limites é ajustado ao abrir; página, modo de leitura e demais preferências ficam.
- FR-5: os outros desenhos com escala (capas, recorte, OCR) respeitam o mesmo teto.
- NFR: testes com PDFs fictícios; `make quality && make check`; CI em Linux, Windows e Android.
