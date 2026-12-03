# Design — kmp-image-edit

- `ImageAdjust.kt` repete as regras de `renderer/src/images/transform.ts` e desenha o resultado com o Canvas do Compose; `encodePng` é a única parte por plataforma (Skia no desktop, `Bitmap` no Android).
- O núcleo não muda: o resultado entra por `image:put` e a referência `{hash, source, alt}` por `review:edit` ou `items:create`, que já preservam o original na varredura.
