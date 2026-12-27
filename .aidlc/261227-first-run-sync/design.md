# Design — first-run-sync

Só interface (`ui/`). Sem mudança em `core/`, `data/`, protocolo ou banco.

- `AppModel.resume`: sem sessão salva e com a pasta padrão vazia, abre a pasta (nada é gravado) para mostrar as
  boas-vindas no lugar do formulário da pasta.
- `FirstRunScreen.kt`: `WelcomeScreen` (sincronizar ou começar do zero; "Usar outra pasta" no PC ou quando a pasta foi
  aberta pelo formulário) e `ConnectScreen` (só o lado do aparelho novo, reutilizando `JoinCard`).
- Sincronizar a partir das boas-vindas: `startFolder` (cria `app.db` e o marcador, como "Começar do zero"), liga a
  sincronização e abre `SyncView.Connect`.
- Pareado: fecha a tela, mostra aviso na lista e chama `syncNow`; os workspaces aparecem pela observação que já existe.
- D-3: ao sair sem parear desliga o que ligou; uma preferência `connecting#<pasta>` cobre o app fechado no meio.
- Lista de workspaces: vazia, o cartão traz "Novo workspace" e "Sincronizar com outro aparelho"; a linha de botões vira
  `FlowRow`.
