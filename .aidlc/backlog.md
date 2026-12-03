# Backlog de intents

Ideias de intents futuras do MIND que ficaram fora do escopo de uma intent em andamento. Não são compromissos: cada item vira uma intent (`/ai-dlc`) quando o autor decidir. Regra do projeto: toda ideia de intent futura entra neste arquivo, e não nas seções de escopo de cada intent (ver M-16 em `memory/project.md`).

Prioridade em MoSCoW. Situação: `Aberto`, `Em intent` (com o nome da pasta) ou `Feito`.

| ID | Ideia | Origem | Prioridade | Situação | Observações |
|---|---|---|---|---|---|
| BL-1 | Calibração (confiança antes de revelar) nos cards | 261117-study-techniques, 1.4 | Could | Aberto | Hoje a confiança vale só para questões; nos cards seria pedida antes de revelar e comparada à nota (Errei a Fácil). Exige dado em `review_log` e mais atrito no estudo diário |
| BL-2 | Rastreio de leitura por material e sugestão automática de pré-teste em material não lido | 261117-study-techniques, 1.4 | Could | Aberto | Hoje o pré-teste é iniciado pelo estudante; não há progresso de leitura por material |
| BL-3 | Geração: digitar a resposta do card antes de revelar o verso | 261117-study-techniques, 1.4 | Could | Aberto | Técnica de geração do livro "Fixe o Conhecimento" |
| BL-4 | Reflexão ao fim da sessão (resumo e anotação opcional) | 261117-study-techniques, 1.4 | Could | Aberto | |
| BL-5 | Reabrir o relatório de um pré-teste já feito (última rodada de cada material, ou histórico) | 261117-study-techniques, pós-Construção | Could | Aberto | Os dados já ficam em `pretest_attempt`; hoje o resumo só aparece uma vez, ao fim da rodada |
| BL-6 | Comparar o pré-teste com o desempenho posterior no mesmo material | 261117-study-techniques, pós-Construção | Could | Aberto | O que errava antes de estudar contra o acerto em Praticar depois; não exige migração nova |
| BL-7 | Importar as questões do próprio documento (modo de transcrever, não de criar) | 261119-generation-relevance, 0.2 | Should | Em intent: 261120-import-exam-questions | Extrai enunciado, texto motivador, alternativas e gabarito fielmente; sem gabarito, o item entra como rascunho para revisão. Depende da classificação de trechos por unidade (C) |
| BL-8 | O modelo pedir o trecho anterior ou seguinte quando precisar de contexto | 261119-generation-relevance, 0.2 | Could | Aberto | Uma rodada por lote, como último recurso na importação de questões (BL-7); a classificação por unidade e o contexto vizinho rotulado cobrem a maior parte dos casos |
| BL-9 | Reavaliar itens já gerados com o juiz de relevância e sugerir descartes | 261119-generation-relevance, 1.4 | Could | Aberto | Fora do escopo por decisão do autor (só novas gerações); a revisão atual já permite descartar à mão |
| BL-10 | Exportar as questões e os cards para arquivo (Markdown, CSV, JSON ou Anki) | 261120-import-exam-questions, 1.4 | Could | Aberto | Saída do app, útil para levar as questões importadas para fora do MIND |
| BL-11 | Tipo de item discursivo (enunciado e resposta esperada, sem alternativas) | 261120-import-exam-questions, 1.4 | Could | Aberto | Exige mudança no estudo e na prática; hoje a importação ignora questões discursivas |
| BL-12 | Imagens em cards e questões | pedido do autor, 2026-11-21 | Should | Em intent: 261121-images-in-cards | UNIT-1 a UNIT-6 feitas e verificadas (anexar, recortar, ampliar, recorte do PDF, backup, planilha em zip); falta a UNIT-7 (figuras sugeridas na importação de provas), que depende da import-exam-questions |
| BL-13 | Geração usar figuras do material (o modelo escolhe qual figura acompanha o item) | 261121-images-in-cards, 1.4 | Could | Aberto | Hoje a geração é só texto; exigiria enviar imagem ao provedor ou indicar a região por regra |
| BL-14 | Oclusão de imagem como novo tipo de card | 261121-images-in-cards, 1.4 | Could | Aberto | Esconder regiões da figura e pedir o rótulo; muda o tipo de card, não só anexa imagem |
| BL-15 | R1 Spike de viabilidade do KMP | roadmap.md, 2026-11-27 | Could | Descartado | O autor decidiu GO sem spike (2026-11-27); os três riscos viram os primeiros Units do walking skeleton da R2 (BL-16) |
| BL-16 | R2 Fundação KMP (`kmp-foundation`): módulos, walking skeleton de risco, contrato, schema compatível, CI e empacotamento | roadmap.md, 2026-11-27 | Must | Em intent: 261127-kmp-foundation | Primeira intent do roadmap de migração para Kotlin Multiplatform; ver `.aidlc/roadmap.md` |
| BL-17 | R3 Sincronização por LAN (`kmp-lan-sync`): protocolo e snapshot neutros, vetor de versões, pareamento por QR, TLS fixado, tela de conflito | roadmap.md, 2026-11-27 | Must | Feita (261201-kmp-lan-sync); falta o teste com o tablet real | Depende da R2; emenda da M-9 (o app abre porta de rede só com a sincronização ativa); marco M1 |
| BL-18 | R4 Estudo no app novo (`kmp-study-core-ui`): cards com FSRS, prática, revisão, estatísticas, tempo e "hoje" no desktop e no Android | roadmap.md, 2026-11-27 | Must | Em intent: 261129-kmp-study-core-ui | Depende da R2; marco M1 |
| BL-19 | R5 Leitor de PDF e livros com caneta (`kmp-reader-ink`): destaques, anotação a caneta, âncoras para cards, anotações sincronizadas | roadmap.md, 2026-11-27 | Must | Aberto | Depende da R4; marco M2 |
| BL-20 | R6 Ingestão e geração no app novo (`kmp-ingestion-generation`): importar materiais, OCR, busca, geração e verificação, provas (BL-7), imagens (BL-12), planilhas | roadmap.md, 2026-11-27 | Should | Aberto | Depende da R4; até lá gerar e importar continuam no Electron |
| BL-21 | R7 Assistente (`kmp-assistant`): chat e recuperação sobre os materiais | roadmap.md, 2026-11-27 | Should | Aberto | Depende da R6 |
| BL-22 | R8 Paridade e cutover (`kmp-parity-cutover`): matriz de paridade fechada, migração dos dados, aposentar o Electron, documentação e releases | roadmap.md, 2026-11-27 | Must | Aberto | Depende da R5 e da R7 |
| BL-23 | Trava de escritor único no Electron (`.mind-writer.lock`) para o convívio com o app KMP | 261127-kmp-foundation, ADR-2 | Should | Adiado | Mudança aditiva no Electron: criar e respeitar o arquivo de trava na pasta de dados. Adiado em 2026-11-29: o app novo só entra em uso depois da migração (R8) e, até lá, grava só numa pasta própria (cópia), nunca na do Electron; volta se o autor passar a usar o app novo no dia a dia antes do corte |
| BL-24 | R4b Prática, caderno e workspaces no app novo (`kmp-practice-notebook`): prática, pré-teste e feedback postergado, caderno de erros, criar, renomear e apagar workspaces, tópicos da revisão | 261129-kmp-study-core-ui, gate 1.1 | Must | Concluído em 261130-kmp-practice-notebook (2026-12-02) | Segunda metade da R4, depois do laço de estudo; mesmo critério de paridade com o núcleo TypeScript |
| BL-25 | Filtros por tópico e material, e a mistura de tópicos, na tela Praticar do app novo | 261130-kmp-practice-notebook, UNIT-6 | Should | Feita (261203-kmp-practice-filters) | O núcleo já aceita o filtro e a mistura; falta a seleção na tela |

## Como usar

- Ao fechar o escopo de uma intent, o que ficou de fora e vale lembrar entra aqui com um ID `BL-n` novo (nunca reaproveitar IDs).
- Ao abrir uma intent a partir de um item, trocar a situação para `Em intent: <pasta>` e, ao concluir, para `Feito`.
- Itens descartados ficam com a situação `Descartado` e o motivo nas observações, para não serem propostos de novo.
| BL-26 | Mostrar na tela de conflito contagens de cards e tentativas dos dois lados (o outro lado ainda não envia contagens) | 261201-kmp-lan-sync, UNIT-5 | Could | Feita (261202-kmp-sync-hardening) | Exigiria um resumo no manifesto do snapshot; hoje a tela mostra versões, datas e alterações registradas |
| BL-27 | Limpar as cópias de segurança de `sync-backups/` (reter as N mais novas ou por idade) | 261201-kmp-lan-sync, UNIT-3 | Should | Feita (261202-kmp-sync-hardening) | Cada troca guarda o banco que sai; sem limpeza a pasta cresce |
| BL-28 | Fusão por linha dos conflitos (em vez de escolher uma versão) | 261201-kmp-lan-sync, 1.4 | Could | Aberto | Exigiria identidade e histórico por linha; só vale depois do uso real |
| BL-29 | Transporte alternativo (Bluetooth, arquivo, ou nuvem opcional) atrás das portas `PeerClient` e `SyncServer` | 261201-kmp-lan-sync, 1.4 | Could | Aberto | A especificação neutra e os vetores já permitem |
| BL-30 | Mostrar no status da sincronização as falhas das trocas automáticas (hoje a busca disparada pelo outro aparelho descarta o resultado) | 261201-kmp-lan-sync, CI do Windows | Should | Feita (261202-kmp-sync-hardening) | No Windows, reabrir o workspace durante a troca faz a busca falhar sem aviso; o status deve guardar o último problema por aparelho e a tela Dispositivos mostrá-lo |
| BL-31 | Busca semântica opcional (embeddings, `embeddings:*`) no app novo | decisão do autor, 2026-12-02 (M-30) | Could | Aberto | Não bloqueia o corte; o app atual usa transformers.js, o novo precisaria de ONNX Runtime e tokenizador na JVM |
