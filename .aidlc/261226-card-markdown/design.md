# Desenho — card-markdown

- `ui/app/DescriptionField.kt` (novo): rótulo, `Segmented` "Renderizado"/"Raw" e, conforme o modo, o campo de texto ou o
  texto renderizado numa moldura. O modo vive só enquanto o diálogo está aberto.
- `ui/CardMarkdown.kt`: ganha a opção de manter as quebras de linha (`MarkdownSoftBreakPolicy.LineBreak`) e o tratamento
  de links; os cards de estudo continuam como estão.
- `ui/app/TaskFields.kt`: troca o campo "Descrição" por `DescriptionField`. É o único ponto em comum com o item 122
  (IDs dos cards), que muda outro trecho do arquivo.
