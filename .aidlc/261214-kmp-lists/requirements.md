# Requisitos — kmp-lists

## Original request
Seguir até poder aposentar o TypeScript. Fatia: U2 da matriz de paridade (busca e paginação nas listas), e o acerto por tópico com "Ver itens" das Estatísticas, que faltavam no app novo.

## Requisitos
- FR-1: busca (a partir de 6 linhas) e páginas, com os tamanhos do Electron: 10 em materiais, gerações, itens de uma geração, erros, tópicos e progresso por material; 15 nas chamadas pagas do mês.
- FR-2: trocar o filtro da tela (situação ou geração na Revisão, tópico no Caderno, mês nos custos) volta à primeira página e limpa a busca.
- FR-3: na Revisão, "Selecionar todos" pega o que a busca encontrou, para a ação em lote não atingir itens escondidos.
- FR-4: cada tópico das Estatísticas mostra o acerto, o número de respostas e "poucos dados", e "Ver itens" abre a seção Itens filtrada por ele; os itens sem tópico têm a mesma entrada.
