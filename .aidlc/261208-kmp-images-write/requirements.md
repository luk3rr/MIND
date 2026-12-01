# Requisitos — kmp-images-write

## Original request
Seguir com o que dá para fazer sem o tablet ("vá seguindo ... sem interrupções"). Segunda fatia da R6c: anexar, contar, limpar e editar as imagens dos itens no app novo. Origem: R6c em `.aidlc/roadmap.md`.

## Intenção e medidas
O app novo mostra as imagens (kmp-images), mas não deixa anexar uma, tirar uma do item, ver quanto espaço ocupam nem remover as que sobraram.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | A leitura do cabeçalho das imagens (PNG, JPEG, GIF, WebP) dá o mesmo resultado que o TypeScript nos arquivos de teste | vetores gravados com `probeImage` e repetidos no Kotlin |
| SM-2 | `image:stats` e `image:sweep` dão as mesmas respostas e gravam as mesmas linhas; `review:edit` e `items:create` com imagens gravam o mesmo texto | cenários gravados com os handlers reais, repetidos no Kotlin e abertos pelo `reopen.ts` |
| SM-3 | Editar item e Novo item deixam anexar e tirar imagens por campo; a Biblioteca mostra o espaço e remove as sem uso | testes de tela e aprovação visual |

## Requisitos
- FR-1: `image:put` valida pelos bytes (nunca pelo nome), guarda o arquivo pelo hash uma vez só e grava a linha; arquivo de 20 MB ou mais só com confirmação.
- FR-2: `image:stats` dá uma linha a cada arquivo que não tem; `image:sweep` remove o que nenhum item aponta, respeitando a carência de uma hora.
- FR-3: `review:edit` troca as imagens do item inteiro só quando elas mudam, recusa imagem não guardada e varre as que sobraram; `items:create` recusa imagem não guardada com o campo.
- NFR-1: sem TypeScript novo no app; cenários só em `scripts/parity/`. O seletor de arquivo é do sistema (desktop e Android); `image:put` recebe os bytes.
