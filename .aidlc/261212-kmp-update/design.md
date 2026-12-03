# Design — kmp-update

- `core/update/`: `Version` e `UpdateService` (guarda em memória o que achou); `UpdateApi` na `CoreApi`, com a porta `LinkOpener` (desktop: `xdg-open` no Linux, `Desktop.browse` nos outros).
- A versão instalada vem de `mind.version` em `kmp/gradle.properties`: vira a versão dos instaladores e a propriedade `-Dmind.version`, usada no aviso, no manifesto do backup e na sincronização.
- A verificação automática só roda no app empacotado (`jpackage.app-path`); `MIND_UPDATE_CHECK=1` força e `0` desliga. No Android a tela não oferece o aviso.
- Paridade: `fixtures/parity/update/` guarda os passos, cada pedido ao GitHub com a resposta usada e as páginas abertas.
- Diferença assumida: quando o sistema recusa abrir o navegador, o app novo diz "Não foi possível abrir a página da nova versão.".
