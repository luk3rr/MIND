# Design — kmp-remember

- Porta `SessionMemory` (`LastPlace`: pasta, workspace, seção) na `ui`; a seção do workspace aberto passa a ser estado do `AppModel`, que volta ao lugar em `resume()`.
- `DesktopMemory` grava `mind-kmp-session.properties` na pasta de configuração do usuário; `placeWindow` repete a regra do Electron (`window-bounds.ts`), com mínimo menor (600×500) porque as telas novas se adaptam.
- A biblioteca de Markdown lê uma `String` em segundo plano. `CardMarkdown` agora lê o documento na hora e entrega o documento pronto; era a causa das falhas intermitentes do `StudySessionTest` (o clique caía onde o botão tinha estado).
