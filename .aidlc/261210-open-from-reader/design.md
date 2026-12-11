# Desenho — open-from-reader

Tudo em `ui`; sem mudança em `core`, `data`, banco ou protocolo.

```mermaid
flowchart LR
  Plus["+ no cabeçalho"] --> Flag[AppModel: seletor pedido]
  Menu[Item no Abertos] --> Flag
  Keys[Ctrl+T] --> Flag
  Flag --> Picker[PdfPicker]
  Picker --> Books[Acervo: view.books]
  Picker --> Mats[library.list + missingOriginals]
  Picker -->|escolha| Open[openBook / openMaterial]
```

- `PdfPicker.kt`: função pura que monta os grupos (filtro, ordem, recentes) e o diálogo com busca e lista preguiçosa.
- O diálogo é hospedado dentro do workspace (onde um material abre como na Biblioteca, janela própria inclusive) e na
  tela sem workspace (só livros).
- `OpenPdfs` guarda as chaves dos últimos mostrados (até 20), gravadas no mesmo JSON de `openPdfs#<pasta>`.
- Ao dispensar o seletor o leitor retoma o foco, para as teclas voltarem sem clique. Abaixo de 440 dp o "Voltar"
  vira só "‹", para o título não sumir ao lado do "+".

### Assumptions & open questions

Nenhuma.
