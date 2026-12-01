# Requisitos — kmp-images

## Original request
Seguir com o que dá para fazer sem o tablet (pedido do autor: "siga"). Primeira fatia da R6c: mostrar as imagens dos itens no app novo (lado da leitura). Anexar, trocar e varrer imagens ficam para a fatia seguinte. Origem: R6c em `.aidlc/roadmap.md`.

## Intenção e medidas
Os itens que vêm do app atual trazem imagens (frente, verso, enunciado, alternativas, comentário), e o app novo hoje diz "tem imagens que o app novo ainda não mostra". Esta fatia lê e mostra.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | `image:get` dá a mesma resposta que o TypeScript (data URL, tipo verificado, tamanho) e o mesmo erro para imagem ausente | cenário gravado com o handler real e repetido no Kotlin |
| SM-2 | Estudar, Praticar (questão e correção) e Revisão mostram as imagens de cada campo; imagem ausente mostra a descrição | testes de tela e aprovação visual |

## Requisitos
- FR-1: `image:get` lê a linha `image` e o arquivo `files/images/<hash>.<ext>` do workspace, sem aceitar caminho do chamador.
- FR-2: as imagens de um campo aparecem em ordem, no tamanho da tela (altura máxima), e cada imagem é pedida uma vez.
- FR-3: imagem que não existe mostra "[imagem não encontrada: descrição]".
- NFR-1: sem TypeScript novo no app; cenário só em `scripts/parity/`. A fixture do banco de revisão passa a trazer um arquivo de imagem.
