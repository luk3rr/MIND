# Requirements — pdf-pen

## Original request

Rewritten from the owner's request (M-19):

Anotar com a caneta durante a leitura de PDFs, com comandos parecidos com os da extensão Rabiscador e apagando também com o botão da caneta. Deve haver um modo em que a caneta navega (rola a página) e um modo de escrita. No computador, o mouse também desenha no modo de escrita.

## 1.1 Intent

Quem estuda pelo leitor de PDF passa a escrever e desenhar sobre as páginas, com S Pen no tablet e com mouse (ou caneta) no computador, sem alterar o arquivo original. Sucesso: anotar, fechar, reabrir e ver tudo no mesmo lugar em qualquer zoom, inclusive no outro aparelho depois de sincronizar.

## 1.4 Scope

Dentro (decisões do dono, 2026-12-24):

- Materiais dos workspaces e livros do Acervo.
- Modos navegar e escrita.
- Caneta, marca-texto, retângulo, elipse, triângulo, borracha (traço inteiro), selecionar e mover, limpar a página, desfazer e refazer.
- Cor, espessura, opacidade, brilho e tinta temporária.
- Persistência e sincronização entre aparelhos.

Fora (backlog ao fechar a intent): exportar o PDF ou a página anotada; apagar só parte de um traço; backup do `acervo.db` (já é o BL-62); texto digitado ou notas sobre a página.

## 2.3 Requirements

### Modos

- FR-1: o leitor tem os modos **Navegar** (padrão ao abrir) e **Escrita**, trocados por um controle sempre visível, também no modo leitura; no computador, também pela tecla `A`, e `Esc` sai da escrita. **Emenda (dono, 2026-12-24):** no modo leitura em Navegar, o botão flutuante de escrever aparece e some junto com a barra do topo (toque nas páginas); em Escrita a barra de anotação continua sempre visível.
- FR-2: em Navegar, a caneta se comporta como o dedo: arrastar rola ou vira a página, um toque não desenha, segurar parado seleciona texto (ou área) e arrasta a seleção; o mouse continua como hoje.
- FR-3: em Escrita, a caneta e o mouse (botão esquerdo) usam a ferramenta escolhida; o dedo continua rolando e dando zoom e nunca desenha; a roda do mouse continua rolando e `Ctrl`+roda dando zoom. Toque da palma com a caneta encostada é ignorado.

### Ferramentas

- FR-4: caneta e marca-texto à mão livre; retângulo, elipse e triângulo por arrasto.
- FR-5: cor (paleta fixa de tinta, a mesma nos dois temas, mais cor personalizada), espessura, opacidade e brilho; caneta, marca-texto e formas guardam cada um os seus.
- FR-6: borracha remove o traço ou a forma inteira que tocar.
- FR-7: apagar momentâneo: botão lateral da S Pen ou ponta de borracha (tablet e computador) e botão direito do mouse segurado (modo Escrita); ao soltar, volta a ferramenta anterior. Em Navegar, o botão da caneta não apaga.
- FR-8: selecionar tocando numa anotação ou arrastando uma área; mover, redimensionar e apagar a seleção (`Delete`).
- FR-9: limpar a página apaga as anotações da página atual, sem confirmação, com desfazer.
- FR-10: desfazer e refazer (botões; `Ctrl+Z`, `Ctrl+Shift+Z` e `Ctrl+Y`) valem para desenhar, apagar, mover, redimensionar e limpar, enquanto o documento está aberto.
- FR-11: tinta temporária some sozinha após 1 a 15 segundos e não é salva nem sincronizada.
- FR-12: ferramenta, estilos e tinta temporária são lembrados neste aparelho; o modo não.

### Dados

- FR-13: anotações guardadas fora do PDF, por documento e página, em coordenadas da página (independentes de zoom e tela), gravadas ao soltar o traço, sem botão de salvar.
- FR-14: materiais guardam no `workspace.db` (entram no snapshot e backup do workspace); livros do Acervo no `acervo.db`.
- FR-15: sincronizam com os aparelhos pareados; anotações criadas nos dois se somam; na mesma anotação mexida nos dois vale a mais recente, como nas outras tabelas; apagar o material ou o livro leva as anotações junto.
- FR-16: se o arquivo do PDF for trocado ou editado, as anotações continuam presas ao número da página e à posição; as de páginas que deixaram de existir ficam guardadas e não aparecem.

### Não funcionais

- NFR-1: o traço aparece enquanto é desenhado, sem atraso perceptível, e uma página com 1000 traços continua rolando sem travar.
- NFR-2: sem dependência nova (M-37); controles de `ui/controls` e cores do tema na interface (M-35); textos em pt-BR.
- NFR-3: sincronização só dentro das regras da M-38; a mudança de formato do banco segue M-41, M-44 e M-45.
- NFR-4: prova no app empacotado e no emulador Android; S Pen e tablet reais ficam declarados como não provados.
