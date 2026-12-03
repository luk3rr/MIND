# Requisitos — kmp-remember

## Original request
Seguir até poder aposentar o TypeScript. Fatia: lembrar a janela e onde a pessoa estava, como o app em Electron (`window:getState`, `window:setLastRoute`, FR-27 do app atual).

## Requisitos
- FR-1: no desktop, o app abre com a janela no tamanho, posição e estado (maximizada) em que foi deixada; se nenhum monitor ligado mostra o lugar salvo, usa o padrão de 1280×800.
- FR-2: ao abrir de novo, o app volta à pasta de dados, ao workspace e à seção da última vez. Workspace que não existe mais deixa na lista; seção indisponível cai em Hoje. Com `MIND_DATA_DIR`, só vale o que foi lembrado daquela pasta.
- FR-3: o texto de um card aparece inteiro de uma vez, sem os botões se deslocarem depois.
- NFR-1: a memória fica num arquivo próprio ao lado, nunca dentro, da pasta de dados; falhar ao ler ou gravar não impede o app de abrir.

## Fora desta intent
Lembrar no Android; lembrar subtelas (uma revisão aberta, o leitor).
