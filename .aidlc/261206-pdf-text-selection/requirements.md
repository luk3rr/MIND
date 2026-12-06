# Requisitos — pdf-text-selection

## Original request
Selecionar um trecho do PDF arrastando o mouse direto sobre o texto, sem precisar ativar o botão de marcar, linha a linha, e também atravessando páginas vizinhas, porque um trecho às vezes começa numa página e termina na seguinte. O que se faz hoje com a seleção (gerar itens com o modelo, criar card, citar) continua funcionando, agora com trecho de várias páginas. (item 52 do dono, 2026-12-06; texto reescrito, M-19)

## 1.1 Intenção e partes interessadas

- Problema: hoje só se seleciona um trecho com o botão de marcar ligado, e a seleção é um retângulo preso à página onde o arrastar começou. Para estudar, a pessoa quer o gesto natural dos leitores de PDF: arrastar sobre o texto, soltar e agir.
- Pessoa afetada: quem estuda com PDFs no leitor do app (desktop). O tablet segue por toque e caneta, fora desta intent (M-22, M-27).
- Sucesso: arrastar sobre o texto de um PDF com texto seleciona do ponto inicial ao final, atravessando páginas; em PDF escaneado a seleção funciona do mesmo jeito, depois de o app reconhecer a página; copiar, criar card, gerar com o modelo e recortar figura continuam funcionando.
- Fora do desenho: edição do PDF, anotações (marca-texto salvo), sincronização do cache de OCR.

## 1.4 Escopo

Dentro:
- Seleção por arrasto, duplo clique (palavra), triplo clique (linha) e shift+clique (estende), com realce nas páginas, também entre páginas e rolando ao arrastar perto da borda.
- Barra flutuante junto ao fim da seleção (Copiar, Criar card do trecho, Gerar com o modelo, Recortar imagem), Ctrl+C e Esc.
- Retângulo de área com Alt + arrastar para recortar figuras; o botão de marcar sai.
- Páginas escaneadas: posição das palavras pelo Tesseract, sob demanda, em cache de arquivo.
- Citação e geração com trecho de várias páginas.
- Dica na faixa do leitor, testes de interface e capturas nos dois temas, guia de estilo, codekb, backlog.

Fora:
- Selecionar em colunas independentes (a ordem é a de leitura do PDF, como a busca já usa).
- Marca-texto persistente, tablet e caneta, sincronizar o cache de OCR.

## 2.3 Requisitos

- FR-1: Arrastar o mouse sobre uma página do leitor, sem ativar nada antes, seleciona o texto do ponto inicial ao ponto final, na ordem de leitura, e realça as linhas e partes de linha selecionadas. Soltar no meio de um espaço em branco seleciona até o caractere mais próximo.
- FR-2: Arrastar até outra página (inclusive no modo contínuo, com a rolagem automática perto da borda da área visível) seleciona o texto do ponto inicial até o final, passando por todas as páginas do meio; páginas intermediárias são realçadas por inteiro. No modo por página, arrastar além do fim da página leva à vizinha apenas pela rolagem automática, e a seleção segue entre elas.
- FR-3: Duplo clique seleciona a palavra sob o ponteiro; triplo clique, a linha; shift+clique estende a seleção até o ponto clicado, também em outra página. Um clique simples limpa a seleção.
- FR-4: Ao soltar com texto selecionado, uma barra flutuante junto ao fim da seleção mostra o que foi selecionado (número de caracteres e a página ou o intervalo, "p. 12 a 13") e oferece Copiar, Criar card do trecho, Gerar com o modelo e Recortar imagem. Ctrl+C copia o texto; Esc limpa a seleção; os atalhos não disparam durante a digitação (como as teclas do vim).
- FR-5: O texto copiado é o das linhas na ordem de leitura, com as linhas unidas por espaço (hifenização de fim de linha fica como está no PDF) e quebra de linha entre páginas trocada por espaço.
- FR-6: O botão de marcar e o modo em que o arrastar desenha retângulo saem. Alt + arrastar desenha o retângulo de área sobre uma página; a barra oferece "Recortar imagem" (e os itens com imagem de hoje: card, questão e anexar a um item) para o retângulo, e para o bloco das linhas quando há texto selecionado.
- FR-7: Criar card do trecho abre o formulário de item com a origem `reader`, a página onde o trecho começa e o trecho (até o limite de 2000 caracteres que o item guarda). [mem: M-13]
- FR-8: Gerar com o modelo envia o trecho selecionado (todas as páginas, unidas por espaço) e a página onde ele começa; acima de 8000 caracteres o botão fica desligado e a barra diz que o trecho é grande demais. O prompt e as conferências são os mesmos de hoje (pacote de paridade intacto).
- FR-9: A fonte de cada item gerado ou criado de um trecho de várias páginas guarda a página onde o trecho CITADO começa; a conferência da fonte busca o trecho nas páginas da seleção (e no começo de cada uma, se o trecho cruzar a quebra) e marca `FULL` quando o trecho está inteiro nelas. "Ver no PDF" abre nessa página. Nada muda no banco nem na sincronização.
- FR-10: Em página sem texto (escaneada), o leitor reconhece a página na primeira vez em que ela é tocada (mostra "Lendo a página…"), obtém a caixa de cada palavra e guarda o resultado num cache de arquivo por página; a seleção passa a funcionar como em FR-1 a FR-5. O cache vale também para materiais já importados, não entra em backup nem sincroniza, e pode ser apagado sem perda (é refeito).
- FR-11: A escolha entre texto do PDF e OCR é automática por página: a página com texto usa as posições do PDF; a sem texto usa o OCR. Sem o OCR disponível ou se ele não reconhecer nada, a página mostra "Esta página não tem texto selecionável" e o Alt + arrastar continua valendo.
- FR-12: Os atalhos novos aparecem na dica da faixa de baixo do leitor, só no desktop (M-22); toda ação da barra tem botão.
- NFR-1: Nenhum dado sai do aparelho por causa da seleção; só o trecho e o pedido vão ao modelo, como hoje (M-24).
- NFR-2: O arrastar acompanha o ponteiro sem engasgar: a posição dos caracteres de uma página é lida uma vez ao tocar a página e fica em memória; o realce de uma linha não recompõe as demais páginas.
- NFR-3: Testes sem dados reais: PDFs de `fixtures/pdfs/` (leitura), cópias e pastas temporárias apagadas ao fim (M-21, M-43); `fixtures/parity/` não é tocada (M-39).
- NFR-4: Acessibilidade e padrão: controles só de `ui/controls`, cores só do tema, nos dois temas (M-35).

## Glossário

- Seleção: do ponto de ancoragem ao ponto de foco, na ordem de leitura, em uma ou mais páginas.
- Ancoragem: onde o arrastar começou; foco: onde está agora.

## Assumptions & open questions

- A-1 (2.3): a ordem de leitura é a do PDF (como a busca) e não corrige colunas; aceito pelo dono ao pedir seleção "linha a linha". Confirmar no gate.
- A-2 (2.3): o Alt é o modificador do retângulo de área porque Shift estende a seleção e Ctrl faz zoom com a roda; a dica entra na faixa. Confirmar no gate.
- A-3 (2.3): no Linux o Alt+arrastar pode ser tomado por alguns gerenciadores de janela; se acontecer, o recorte continua pelo botão "Recortar imagem" do bloco do texto selecionado. Provar no uso real.
