# Requisitos — kmp-image-paste

## Original request
Seguir até poder aposentar o TypeScript. Fatia: colar e arrastar imagens para os campos dos itens, como o `ImageField` do app em Electron.

## Requisitos
- FR-1: no desktop, soltar arquivos sobre um campo (texto e imagens) os anexa a ele, na ordem; o campo ganha uma borda enquanto os arquivos estão sobre ele. O que não é imagem é recusado com a mensagem do núcleo.
- FR-2: Ctrl+V escrevendo no campo anexa a imagem copiada ou os arquivos de imagem copiados; sem imagem na área de transferência, o texto é colado como sempre. Texto que vem acompanhado de um desenho de si mesmo (planilhas) continua texto.
- FR-3: arquivo grande pede confirmação, como ao escolher pelo seletor.

## Fora desta intent
Android.
