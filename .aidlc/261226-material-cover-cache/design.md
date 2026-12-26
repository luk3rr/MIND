# Design — capas dos materiais em disco

- **Onde:** `<pasta de dados>/cache/materials/<pasta do workspace>/`, ao lado de `cache/acervo`. Fora de `workspaces/<pasta>`, então fica fora do backup (que leva só `workspace.db` e `files/`) e da troca entre aparelhos.
- **Chave:** `<uid do material>-<tamanho>-<data de modificação>.png` do original, o mesmo `coverName` do Acervo. Só consulta o sistema de arquivos; não calcula hash.
- **Miniatura:** PNG da primeira página em 0,75 px por ponto (cerca de 446 px numa página A4), como era desenhada antes. Decisão do dono: manter a nitidez em vez dos 360 px do Acervo.
- **Mecanismo único:** a gravação atômica (`.part` + renomear), leitura e remoção saem de `FolderBookFiles` para uma classe de pasta de capas usada pelos dois caches.
- **Limpeza:** nome novo apaga os outros do mesmo uid; excluir material apaga as dele; excluir workspace apaga a pasta; na primeira capa pedida de cada workspace por execução, saem as de materiais que não existem mais (cobre remoções vindas da sincronização).
- **Corrompido:** o core confere assinatura e fim do PNG; se a tela não conseguir decodificar, pede de novo uma vez, forçando o desenho.
- **Pasta só de leitura** (não marcada ou com outro escritor): desenha e não grava.
- **Rolagem:** geração sob demanda por cartão (como hoje); decodificação fora da thread da tela. O limite de 120 capas em memória continua.
- **Limite conhecido:** PDF protegido ou quebrado não tem capa e é tentado de novo a cada abertura.
