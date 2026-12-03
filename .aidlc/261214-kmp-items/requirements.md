# Requisitos — kmp-items

## Original request
Seguir até poder aposentar o TypeScript. Fatia: a seção "Itens" do Electron (`ItemsPage`), que não tinha equivalente no app novo nem linha na matriz de paridade (os canais dela já existiam no Kotlin, por isso a contagem não a mostrou).

## Requisitos
- FR-1: a seção Itens lista todos os itens do workspace, em páginas de 20, com a contagem e quantos estão sem tópico.
- FR-2: filtros por situação (padrão "em uso"), tipo, origem, material e tópico (inclusive "sem tópico"), e um botão que os limpa.
- FR-3: busca por todas as palavras, sem distinguir maiúsculas e acentos, em frente, verso, tópico e material; aparece a partir de 6 itens.
- FR-4: selecionar um, a página ou todos os da busca, e atribuir ou remover tópico, aprovar, restaurar ou descartar (com confirmação); o resultado diz quantos mudaram.
- FR-5: editar um item pela lista; criar item e importar planilha a partir da seção, com "Ver os importados" no fim.
- FR-6: numa pasta só de leitura, a lista aparece sem nenhuma ação.
- FR-7: o menu lateral mostra todas as seções na janela padrão e rola quando a janela é baixa.
