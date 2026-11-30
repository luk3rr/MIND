# Requisitos — kmp-library-review

## Original request
Seguir com o que dá para fazer sem o tablet. Fatia R6a da R6 do roadmap: a biblioteca de materiais e a revisão de itens no app novo, tudo offline e sem o provedor de IA: listar e organizar os materiais e seus trechos, buscar nos trechos, criar cards e questões à mão e revisar, aprovar, descartar e editar itens. Origem: R6 em `.aidlc/roadmap.md`.

## 1.1 Intenção

O app novo estuda e pratica, mas ainda não mostra a Biblioteca (materiais e trechos) nem deixa criar ou revisar itens: tudo isso só existe no Electron. Esta fatia traz as telas e os canais que não dependem de rede nem de IA. Importar arquivos (PDF, Markdown, web), gerar com o modelo, importar provas e imagens ficam para as próximas fatias.

**Canais desta fatia (18).**

| Área da matriz | Canais |
|---|---|
| 2/3/4 Materiais, trechos e busca | `material:list`, `material:rename`, `material:setSubject`, `material:setChunkLabel`, `material:delete`, `material:chunks`, `material:search` |
| 13 Criação manual | `items:create`, `source:resolve`, `items:bulk` |
| 6 Revisão | `review:list`, `review:get`, `review:approve`, `review:discard`, `review:approveAll`, `review:edit`, `review:discardApproved`, `review:restore` |

Ficam de fora: `material:import`, `importUrl`, `analyze`, `openOriginal`, `generation:*`, `selection:*`, `assist:improve`, `import:*`, `image:*`, `reader:*`, `chat:*`, `embeddings:*`, `settings:*`.

## Medidas de sucesso

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Os 18 canais dão as mesmas respostas e gravam as mesmas linhas que o núcleo TypeScript | fixtures gravadas pelos handlers do TypeScript e repetidas pelo Kotlin |
| SM-2 | Os bancos que o Kotlin grava abrem de volta no núcleo do Electron | `reopen.ts` estendido |
| SM-3 | A busca nos trechos dá a mesma ordem e a mesma pontuação do TypeScript | fixtures de busca |
| SM-4 | As telas Biblioteca, Revisão e Criar funcionam no desktop e no tablet, só gravando em pasta marcada | testes de tela e aprovação visual |

## Restrições de partida
Sem TypeScript novo no app (Electron congelado); os cenários de paridade entram em `scripts/parity/` como nas intents anteriores [mem: M-21]; testes só em cópias temporárias; AGPL [mem: M-6]; textos em pt-BR [mem: M-8]; mockups em HTML [mem: M-23].
