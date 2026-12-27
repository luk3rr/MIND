# Requirements — sync-indicator

## Intenção
Um ícone na barra de status, ao lado do botão do tema, que mostra a situação da sincronização e abre um popup pequeno com
o resumo: estado, aparelhos, últimas atualizações, arquivos pendentes e atalho para a tela de sincronização.

## Levantamento (o que o código já expõe)
- `SyncApi.status`: ligada, `LiveState` (desligada, ao vivo, pausada, sem aparelho, com falha), aparelhos pareados
  (online, última troca, último problema).
- `SyncApi.files`: fila de arquivos originais (baixando, na fila, grande demais, sem espaço, aguardando, falhou).
- `SyncApi.history()`: trocas com direção, contagens por tipo e horário; textos prontos em `HistoryText.kt`.
- Falta: saber que há uma troca de dados em andamento (só a fila de arquivos diz). Exige um campo em memória no
  `SyncStatus`, sem mudança de protocolo nem de banco.
- A "barra inferior com o botão do tema" é a `StatusBar` (PC e tablet com 840 dp ou mais). Abaixo disso não há barra:
  só as abas de baixo. A tela Workspaces também não tem barra.

## Decisões do dono (2026-12-27)
- D-1: o ícone segue o botão do tema: aparece onde há barra de status (inclusive o tablet em pé com a tela
  maximizada, quando a largura mantém a moldura larga). Em janela pequena não aparece e a sincronização fica só em
  Configurações → Dispositivos.
- D-2: o ícone fica centrado na altura da barra.
- D-3: o popup tem "Sincronizar agora" e "Pausar/Retomar"; desligada ou sem pareamento, "Ligar" ou "Parear aparelho".
- D-4: "Últimas atualizações" mostra as 3 últimas trocas do histórico.
- D-5: o ícone aparece esmaecido mesmo com a sincronização desligada.
- D-6: os botões de tema e de sincronização mostram só o ícone, num alvo mais largo, para o toque; o texto fica na
  dica e na descrição para leitor de tela.

## Requisitos funcionais
- FR-1 Ícone com um desenho por estado: desligada, sem pareamento, sem aparelho, em dia, sincronizando (giro discreto),
  concluída (breve), atenção e pausada. Dica no PC e descrição para leitor de tela.
- FR-2 Clique ou toque abre um popup ancorado ao ícone, no estilo dos menus "Mais"; Esc e voltar fecham só o popup.
- FR-3 O popup mostra estado, aparelhos (nome, última troca, problema), últimas atualizações, arquivos pendentes e
  atalho para a tela de sincronização.
- FR-4 Atualiza em tempo real a partir do estado existente.

## Não funcionais
- NFR-1 Sem mudança de banco nem de protocolo de sincronização.
- NFR-2 Nada roda parado: sem consulta periódica; animação só enquanto há troca.
- NFR-3 PC e tablet, textos em pt-BR, controles em `ui/controls`, guia de estilo (M-35).
