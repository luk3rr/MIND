# Requirements: tempo de leitura do dia e do documento no leitor

## Original request

Mostrar no leitor, além do tempo total de leitura, o tempo no documento atual, lado a lado; no modo leitura, mostrar isso quando o menu estiver visível. Acréscimo do mesmo pedido: o menu do modo leitura mostra também o nome do arquivo atual.

(Reescrito, M-19.)

## Como era

O rodapé do leitor mostrava "Tempo mm:ss": o cronômetro da **sessão em curso** (não o total do dia), que zera depois de uma pausa de mais de 10 min e continua somando na troca de documento. No modo leitura não aparecia tempo nenhum.

## Decisões do dono (2027-01-02)

| ID | Decisão |
|---|---|
| D-1 | O número total passa a ser a **leitura de hoje**, como em Tempo e na meta do dia (substitui o cronômetro da sessão no leitor). |
| D-2 | O tempo "neste documento" é **só o de hoje**. |
| D-3 | Plano aprovado: rodapé e menu do modo leitura, com o nome do documento no menu. |

## Requisitos

| ID | Requisito |
|---|---|
| FR-1 | O leitor mostra lado a lado "Leitura hoje" e "Neste documento", no formato de duração do app. |
| FR-2 | No modo leitura, o menu aberto mostra os dois e o nome do material ou livro; com o menu oculto nada muda. |
| FR-3 | Nome longo: uma linha com reticências e o nome inteiro na dica (ponteiro parado ou toque longo). |
| FR-4 | Vale para PDF, EPUB, MOBI, aba e janela separada, em 1000, 800 e 380 dp. |
| FR-5 | Os números vêm das sessões já gravadas e do motor de tempo; sem contagem nova, migração ou mudança de protocolo. |
