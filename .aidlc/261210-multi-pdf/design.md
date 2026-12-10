# Desenho — multi-pdf

Tudo em `ui`; sem mudança em `core`, `data`, banco ou protocolo.

```mermaid
flowchart LR
  Open[Biblioteca, Acervo, Ver no PDF] --> Pdfs[OpenPdfs no AppModel]
  Pdfs --> Tabs[Abas no leitor]
  Pdfs --> Button[Botão Abertos n]
  Pdfs --> Memory[SessionMemory por pasta de dados]
  Pdfs -->|só o atual| Reader[ReaderScreen]
```

- `OpenPdfs` (app inteiro): lista de `OpenPdf` (chave `material:workspace:id` ou `book:uid`, título, origem, página,
  total, zoom, modo), o atual e se o leitor está à vista. Substitui `ShellModels.reader` e `AcervoModel.reading`.
- O `ReaderModel` de cada item é criado na primeira vez que é mostrado e fica vivo enquanto a aba existir; as páginas
  desenhadas pertencem à composição e somem ao trocar. Ao sair de um PDF a posição é salva.
- Material guarda zoom e modo na lista (o banco só guarda a página); livro já guarda tudo no `acervo.db`.
- Um material de outro workspace usa figuras, tópicos e criação de itens do workspace dele.
- Workspace apagado: as abas dele saem na próxima leitura da lista de workspaces. Material ou livro que sumiu: a aba
  mostra o erro de abertura e pode ser fechada.
- Persistência: JSON numa preferência `openPdfs#<pasta>`, sem arquivo novo.
- Atalhos: a janela principal passa as teclas antes (como o "Ir para").

## ADR-1: manter o modelo de cada aba vivo

Recriar a partir do estado salvo perderia busca e seleção e releria o texto das páginas. O custo de um modelo parado é
pequeno (texto das páginas visitadas), porque os desenhos não ficam nele.
