# Requisitos — kmp-ingest-text

## Original request
Seguir até poder aposentar o TypeScript. Quinta fatia: adicionar materiais no app novo, começando pelos arquivos de texto e Markdown, com a divisão em trechos igual ao TypeScript. PDF, Word, páginas da web e OCR (PDFBox e Tesseract, decisão M-26) ficam nas intents seguintes. Origem: área 14 da matriz de paridade.

## Intenção e medidas
Os materiais só chegavam ao app novo copiando a pasta de dados do app atual. Esta intent faz o app novo ler um arquivo, guardá-lo no workspace e indexar o texto em trechos, em segundo plano.

| ID | Medida | Como se verifica |
|---|---|---|
| IT-1 | `material:import` de arquivos `.md`, `.markdown` e `.txt` cria o mesmo material, a mesma tarefa e os mesmos trechos (seções, divisão em parágrafos e frases) que o TypeScript, inclusive os arquivos recusados (extensão, UTF-8, sem texto) | cenário gravado com os handlers reais (20 passos, linhas de `material`, `job` e `chunk`) e repetido no Kotlin |
| IT-2 | O nome do arquivo guardado é limpo como no TypeScript | testes do núcleo e cenário |
| IT-3 | A Biblioteca tem "Adicionar arquivo", mostra o material "Importando" e atualiza sozinha até ele ficar pronto ou falhar | testes de tela e aprovação visual |

## Requisitos
- FR-1: a leitura roda em segundo plano; a resposta de `material:import` traz o material `queued` com a tarefa.
- FR-2: o arquivo original fica em `files/<id>/<nome>` na pasta do workspace.
- FR-3: PDF e Word são reconhecidos, mas recusados com uma mensagem clara até as intents seguintes.
- NFR-1: sem biblioteca nova; o núcleo não usa APIs da JVM.
