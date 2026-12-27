# Design — screen-patterns

- `controls/BackLink`: "‹ Destino" em texto, no topo. Os botões "Voltar" no rodapé e nos estados vazios saem.
- `ScreenTitle(título, ajuda)`: título com `HelpButton`.
- `withKey(rótulo, tecla, keyboardHints)` monta o rótulo; `HelpHint` passa a abrir também com clique e toque.
- Ícones de anotação ganham dica com o nome e a tecla (ponteiro e toque longo).
- `PageControls`, extraído do `Pager`, atende os Trechos, cujas páginas vêm do banco (sem número de página).

## Decisões (tomadas por delegação, para o dono rever)
- Ctrl+S continua abrindo "Ir para…": nenhuma tela tem ação de salvar que a tecla atrapalhe, o atalho já é conhecido e
  está escrito na barra de status.
- O cabeçalho do leitor mantém "‹ Voltar": o destino depende de onde o PDF foi aberto.
- "Cancelar" no pareamento continua no rodapé: cancela uma operação, não é navegação.
- "‹ ›" do mês em Configurações (como no calendário), "Anterior/Próxima" das questões e as setas do leitor ficam: não
  são paginação de lista.
- Textos que continuam à vista: consentimento, formato da planilha e o começo do pré-teste.
- "Geral" continua com o título "Configurações" (nome do menu).
