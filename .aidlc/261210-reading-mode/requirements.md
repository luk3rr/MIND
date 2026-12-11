# Requisitos — reading-mode

## Original request

Pedido do dono, reescrito (M-19): disponibilizar um modo leitura que oculta os comandos da tela de PDF para
aproveitar ao máximo o espaço de leitura, no PC e no tablet.

## Decisões do dono (2026-12-10)

| ID | Decisão |
|---|---|
| D-1 | Entra pelo botão "Modo leitura" do leitor ou pela tecla F; tocar/clicar na página sem arrastar mostra ou esconde uma barra flutuante; Esc e o voltar do Android saem do modo antes de fechar o leitor |
| D-2 | Visível só o número da página, numa etiqueta pequena; sem ✕ fixo |
| D-3 | Modo leitura esconde só o que é do MIND |
| D-4 | Modo foco é opcional e imersivo (barras do sistema no Android, tela cheia no PC), ligado por uma chave na barra flutuante ou Shift+F; Esc/voltar sai dos dois de uma vez |
| D-5 | Barra flutuante com o essencial: Sair, Abertos (n), página e Foco |
| D-6 | Trocar de PDF mantém o modo; sair do leitor ou fechar o último PDF o desliga |
| D-7 | Não é lembrado: todo PDF abre com os comandos |

## Requisitos funcionais

- FR-1 (Must): no modo leitura somem cabeçalho e abas, barra de ferramentas, painel lateral, faixa de baixo, avisos do
  app, menu lateral ou de baixo e barra de status; as páginas ocupam toda a área.
- FR-2 (Must): etiqueta "página / total" no canto de baixo.
- FR-3 (Must): toque, caneta ou clique sem arrastar mostra/esconde a barra flutuante; com seleção, o toque só a limpa;
  selecionar texto esconde a barra.
- FR-4 (Must): seleção (e sua barra de ações), gestos, zoom, rolagem, teclas do leitor e Ctrl+Tab/Ctrl+W continuam.
- FR-5 (Must): F liga e desliga o modo; Shift+F liga e desliga o foco (entrando no modo se preciso); Esc limpa a
  seleção e, sem seleção, sai do modo; o voltar do Android igual. "/" e Ctrl+F saem do modo e vão para a busca.
- FR-6 (Must): modo foco esconde as barras do sistema no Android (deslizar da borda as mostra por instantes) e põe a
  janela em tela cheia no PC; ao sair, tudo volta como estava, inclusive janela maximizada.
- FR-7 (Must): vale também nas janelas próprias do leitor no PC, cada uma com o seu estado.
- FR-8 (Should): a ajuda do leitor lista as teclas novas; dicas de teclado só no PC.

## Não funcionais

- Nada novo no banco, na sincronização ou nas preferências. Telas conforme `docs/guides/style-guide.md`, dois temas.

## Fora do escopo

Lembrar o modo, zoom/busca na barra flutuante, abas na barra flutuante.
