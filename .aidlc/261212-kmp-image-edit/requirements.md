# Requisitos — kmp-image-edit

## Original request
Seguir até poder aposentar o TypeScript. Fatia: o que faltava nas imagens dos itens em relação ao Electron (recortar, girar, legendar, reordenar, substituir).

## Requisitos
- FR-1: cada imagem de um campo pode ter a legenda escrita (até 300 caracteres), mudar de posição, ser substituída (mantendo a posição e a legenda) e ser tirada.
- FR-2: "Editar" gira em passos de 90 graus e corta as bordas em porcentagem, com prévia, sempre a partir do original; o resultado é uma imagem nova em PNG que aponta para o original, e sem mudança volta o original.

## Fora desta intent
Colar (Ctrl+V) e arrastar um arquivo para o campo.
