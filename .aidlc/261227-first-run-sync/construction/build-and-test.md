# Build and test — first-run-sync

- `make quality`: sem problemas. `make check`: sem falhas, já sobre a `main` com o indicador de sincronização e a regra de rótulos de botão.
- PC, pasta de dados vazia: boas-vindas, "Sincronizar com outro aparelho" acha o outro aparelho na rede, pareia por
  código e os dois workspaces chegam, sem duplicar.
- Tablet (AVD 1600x2560, 800 dp em pé), instalação nova: o mesmo caminho até receber os workspaces do PC; "voltar"
  sem parear deixa a sincronização desligada; botões inteiros também com a fonte do Android em 1,5x.
- Não testado: leitura do QR code (o emulador não tem a câmera apontada para a tela) e tablet físico.
