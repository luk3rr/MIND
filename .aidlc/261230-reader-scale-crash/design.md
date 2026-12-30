# Desenho

## Fonte única (FR-1, FR-2)
- `safeScale(asked, points)` (core) passa a aplicar o piso (0,1) e o teto (16 MP da imagem final).
- `ReaderRenderInput` exige só escala finita e positiva; saem as constantes 0,25 e 4,0.
- A tela calcula `drawScale` com a mesma função e perde o piso próprio.

```mermaid
flowchart LR
  zoom[zoom × densidade] --> safe[safeScale: piso e 16 MP] --> draw[motor de PDF]
```

Descartado: limitar o zoom da tela a 4,0. Uma página A4 num celular já pede mais que isso no zoom que ajusta à largura de um tablet ou nas páginas pequenas.

## Sem queda (FR-3)
- A fonte do leitor é embrulhada uma vez: exceção ou falta de memória viram `Result.Fail` com mensagem em pt-BR e o erro é registrado no console. Cancelamento passa direto.
- O recorte e a decodificação da imagem têm a mesma proteção.
- O tratamento global do Compose não muda: erros fora do leitor continuam visíveis.

## Zoom salvo (FR-4)
Ao conhecer os limites pela primeira vez, o zoom restaurado é ajustado para dentro deles.

## Outros caminhos (FR-5)
Capas do Acervo e OCR passam a usar `safeScale`.
