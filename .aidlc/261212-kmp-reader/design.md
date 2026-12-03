# Design — kmp-reader

- As janelas separadas são fornecidas pela plataforma (`ReaderWindowHost`, no `desktopApp`); cada uma tem o seu modelo e fecha ao sair do workspace. O foco numa delas conta como foco no app, e a passagem de uma janela a outra (até 250 ms sem foco) não pausa o cronômetro.
- As regras ficam no `core` (`reader/`): resolução do material, limites de pixels, cache de 12 páginas, busca sem acentos, localização do trecho (inteiro, ou as 12, 6 ou 3 primeiras palavras), posição em `meta` e recorte a 200 dpi.
- A seleção é um retângulo arrastado sobre a página: o trecho são as linhas inteiras cujo meio cai dentro dele (até 2000 caracteres) e o card feito dele guarda a origem `reader` com material, página e trecho; o recorte vira imagem da frente de um card ou do enunciado de uma questão.
- O motor de PDF é a interface `PdfDocuments` (tamanhos, caracteres com caixas, desenho de uma área). No desktop é o PDFBox (M-26), com até 3 documentos abertos, carregados dos bytes.
- Paridade: o PDFBox e o mupdf desenham diferente, então `fixtures/parity/reader/` guarda tamanhos, textos, páginas dos achados, mensagens e linhas de `meta`; as caixas são comparadas com folga de 2 pt na horizontal e 4 pt na vertical.
