# Design — kmp-item-fix

- `ItemFix` (modelo) e `ItemActions` (tela) compartilhados por `StudyRunModel` e `PraticarModel`; o diálogo de edição passou a receber a função de salvar (`saveItem`), usada também pela Revisão.
- No Praticar as ações ficam abaixo dos botões de navegação, para não deslocar "Próxima".
- Diferença do Electron: lá a edição só atualiza o enunciado e o comentário na sessão; aqui também as alternativas e as imagens.
