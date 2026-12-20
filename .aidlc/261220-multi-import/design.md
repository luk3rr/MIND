# Desenho — multi-import

Núcleo quase intacto; o trabalho é em `ui` e nos seletores de `desktopApp` e `androidApp`.

```mermaid
flowchart LR
  Btn["Adicionar arquivos"] --> Pick[MultiFileChooser]
  Drop["Soltar na Biblioteca (PC)"] --> Expand[expandir pastas]
  Pick --> Model[BibliotecaModel.addFiles]
  Expand --> Model
  Model --> Dup{repetidos?}
  Dup -->|sim| Dlg[Diálogo: importar / pular / cancelar]
  Dup -->|não| Loop
  Dlg --> Loop[para cada arquivo: ler bytes, importFiles, load]
  Loop --> Summary[Aviso: n adicionados, pulados, falhas]
```

- `PickedItem(name, read: suspend () -> ByteArray)` e `MultiFileChooser = suspend (extensions) -> List<PickedItem>`
  em `PickedFile.kt`, com `LocalMultiFileChooser`; `MindApp` ganha `pickFiles`. O `FileChooser` de arquivo único
  continua para a importação de cartões.
- PC: `pickFilesDialog` com `FileDialog.isMultipleMode = true` e `dialog.files`; `droppedItems(paths)` expande
  pastas (recursivo, sem links simbólicos, só `extensions`, teto 500). Soltar usa `Modifier.dragAndDropTarget` do
  Compose na raiz da Biblioteca.
- Android: `ActivityResultContracts.GetMultipleContents` ("*/*"); o nome vem de `displayName(uri)` e a leitura é
  adiada para quando for a vez do arquivo.
- Núcleo: `MaterialImportApi.storedName(raw)` (o nome como `sanitizeFilename` o guarda) para a interface comparar com
  `MaterialView.filename` sem duplicar a regra.
- `BibliotecaModel.addFiles(items)`: separa repetidos, pede a decisão (estado `pendingDuplicates` que a tela mostra
  como diálogo), importa em série, recarrega a cada arquivo, junta os erros e escreve o resumo em `addNotice`/`error`.
  `addFile` (um arquivo) passa a chamar `addFiles`.
- Mockup: `mockups/multi-import.html` (importando, repetidos, resumo com falhas, soltando, tablet).

### Assumptions & open questions

Ver A-1 e A-2 em `requirements.md`.
