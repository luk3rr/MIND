# Roadmap: MIND multiplataforma (Kotlin Multiplatform)

Status: draft · Criado em 2026-11-27 · Revisar a cada intent concluída

Este arquivo é o mapa do objetivo final. Cada linha da seção "Intents" vira um item `BL-n` em `backlog.md` (M-16) e depois uma intent própria em `.aidlc/<YYMMDD>-<label>/`. Se uma intent mudar o plano, atualize este arquivo antes de abrir a próxima.

## Objetivo final

O MIND vira uma **central de estudos multiplataforma** (Linux, Windows e tablet Android), com:

- núcleo em Kotlin Multiplatform rodando na JVM nos três alvos e interface em Compose Multiplatform;
- estudo offline em qualquer dispositivo, com **sincronização por rede local** entre vários dispositivos pareados (QR, TLS com certificado fixado, escolha da versão em caso de divergência);
- leitor de PDF e de livros nativo, com **anotação a caneta** no tablet;
- geração de cards e questões, importação de provas e assistente, no mesmo app;
- compatibilidade com os dados atuais (`workspace.db` do MIND em Electron abre no app novo).

### Fora de escopo (por ora)

iOS e web. O código comum evita bibliotecas só de JVM quando houver alternativa barata, para não fechar essa porta.

## Decisões já tomadas (da discussão que originou o roadmap)

| Tema | Decisão |
|---|---|
| Plataformas | Linux, Windows, Android. Sem iOS e sem web agora |
| Linguagem e UI | Kotlin Multiplatform (JVM nos três alvos) com Compose Multiplatform |
| Migração | Por partes; o MIND em Electron continua vivo até a paridade |
| Sincronização | Só LAN, os dois apps abertos; topologia em malha; vários dispositivos desde o início; vetor de versões por workspace |
| Unidade de troca | Snapshot por workspace (consistente via backup do SQLite) mais arquivos por hash |
| Conflito | O usuário escolhe qual versão de qual dispositivo manter; premissa de um dispositivo em uso por vez |
| Disparo | Automático com aviso, mais botão manual |
| Nunca sincroniza | Chave do provedor de IA, consentimento e configurações do dispositivo |
| Tablet | Estudo primeiro; gerar e importar podem ficar no PC no começo; caneta e leitor nativo são essenciais |
| Transporte | Camada trocável; protocolo e formato do snapshot especificados de forma neutra, com vetores de teste |

## Mapa

```mermaid
flowchart LR
  R1["R1 spike (descartada, vira walking skeleton da R2)"] -.-> R2["R2 fundação KMP"]
  R2 --> R3["R3 sincronização LAN"]
  R2 --> R4["R4 estudo: núcleo e UI"]
  R3 --> M1(("M1 estudar no tablet com sync"))
  R4 --> M1
  R4 --> R5["R5 leitor com caneta"]
  R5 --> M2(("M2 leitor e anotações"))
  R4 --> R6["R6 ingestão e geração"]
  R6 --> R7["R7 assistente"]
  R7 --> R8["R8 paridade e cutover"]
  M2 --> R8
```

Setas indicam dependência. M1 e M2 são marcos em que o app já é útil no dia a dia.

## Intents

| ID | Label sugerido | O que entrega | Depende de | Marco |
|---|---|---|---|---|
| R1 | `kmp-feasibility-spike` | **Descartada em 2026-11-27** por decisão do autor (GO já tomado). Os três riscos que ela validaria passam a ser os primeiros Units do walking skeleton da R2: LaTeX e Markdown no Compose (desktop e Android), PDF mais tinta com a caneta, abrir um `workspace.db` real com SQLDelight e rodar uma revisão FSRS (portar `ts-fsrs` ou JNI para `fsrs-rs`) | nada | |
| R2 | `kmp-foundation` | **Primeira intent, Construction concluída em 2026-11-29 (todos os Units verificados; pendências: latência da caneta no tablet e primeira execução da CI).** Repositório e módulos Gradle, walking skeleton que valida os três riscos acima (com ADRs das escolhas de biblioteca), `commonMain` com o contrato do núcleo (esquemas exportáveis), schema e migrações compatíveis com o atual, decisão do período com dois apps, CI e empacotamento (.deb, instalador Windows, APK), memórias M-4/M-5 emendadas para o app novo. Se um risco reprovar, a intent para e o roadmap é revisto | nada | |
| R3 | `kmp-lan-sync` | Especificação neutra do protocolo e do snapshot com vetores de teste, vetor de versões, pareamento por QR, TLS fixado, mDNS com IP manual, tela de conflito, emenda da M-9. Primeiro entre dois desktops, depois com o Android | R2 | M1 |
| R4 | `kmp-study-core-ui` | Cards (FSRS), prática, revisão, estatísticas, tempo e "hoje" no desktop e no Android, offline, em Compose | R2 | M1 |
| R5 | `kmp-reader-ink` | Leitor de PDF e de livros (EPUB), destaques, anotação a caneta, âncoras para cards, anotações no snapshot sincronizado | R4 | M2 |
| R6 | `kmp-ingestion-generation` | Importar materiais (PDF, Word, Markdown, web), OCR, chunks e busca, geração e verificação com o provedor de IA, importar provas (BL-7), imagens (BL-12), planilhas | R4 | |
| R7 | `kmp-assistant` | Assistente e chat sobre os materiais, com recuperação | R6 | |
| R8 | `kmp-parity-cutover` | **Concluída em 2026-12-03**; a primeira release (v1.0.0, BL-32) saiu em 2026-12-05. Lista de paridade fechada, migração dos dados do Electron, aposentar o Electron, documentação e releases | R5, R7 | |

M1 ("estudar no tablet com sync") é o primeiro ponto em que o objetivo vira uso real, por isso R3 e R4 vêm antes do leitor e da geração.

## Plano enquanto o tablet não chega (revisto em 2026-11-29)

O tablet real só chega em alguns dias. Ele é necessário para pouca coisa; o resto avança no desktop e no emulador `tablet`.

| Depende do tablet real | O que fica esperando |
|---|---|
| T-8.6 (R2) | Comparar a latência da caneta com um app de anotação nativo (SM-5) |
| R3, passo final | Sincronizar de verdade pela rede local com o Android (o emulador fica atrás de NAT) |
| R5, ajuste fino | Calibrar pressão, previsão e rejeição de palma da caneta |

Ordem sugerida até o tablet chegar, do que mais destrava para o que menos:

1. **R4, estudo no núcleo e na interface.** É o maior bloco e não precisa do tablet: o núcleo roda no desktop, e a tela no emulador cobre o Android. Entrega o M1 junto com a R3. O app novo grava só numa pasta própria (cópia dos dados), nunca na do Electron.
2. **R3, protocolo neutro e entre dois desktops.** Especificação do protocolo e do snapshot com vetores de teste, vetor de versões, pareamento por QR e TLS fixado, testados entre dois processos no PC. O teste com o tablet real é o último passo.
3. **R5, parte do leitor sem caneta.** PDF e EPUB no desktop, destaques e âncoras para cards. A tinta fina espera o tablet.

**BL-23 (trava de escritor único no Electron) está adiado:** o app novo só entra em uso depois da migração, então os dois apps não disputam a mesma pasta; volta se o autor decidir usar o app novo no dia a dia antes do R8. A migração dos dados é uma importação única no R8.

Do lado do autor, antes da R4: `git push` para a primeira execução da CI (`.github/workflows/kmp-ci.yml`).

## Riscos que atravessam as intents

- **Período com dois apps.** Até a R6, gerar e importar continuam no Electron. É preciso definir como o app novo abre os dados do atual sem dois escritores ao mesmo tempo (decisão do R2).
- **Interface sem web.** KaTeX, Markdown rico e CSS saem. O R1 valida a substituição.
- **FSRS em Kotlin.** Sem implementação oficial; o R1 escolhe entre portar e JNI.
- **Tamanho da reescrita.** Cerca de 33 mil linhas de TypeScript entre núcleo e interface. Estimativa grosseira de 6 a 12 meses parciais, a revisar após o R1.
- **Licença.** O projeto é AGPL-3.0; toda dependência nova precisa ser compatível (M-6).

## Como o objetivo não se perde

1. Este roadmap é revisado no fim de cada intent (retrospectiva), com a situação de cada R-n.
2. A **matriz de paridade** (área do app atual contra o app novo, com destino e situação) está em `.aidlc/parity-matrix.md`, criada na R2; cada intent a atualiza e a R8 só fecha com todas as linhas prontas.
3. Cada intent cita o ID R-n de origem em `requirements.md` (`## Original request`).

## Retrospectiva da R2 (2026-11-29)

- **Resultado:** os três riscos da R1 passaram. SQLDelight abre o `workspace.db` sem alterá-lo (SQLite empacotado em todos os alvos, porque o do Android não tem FTS5); o FSRS foi portado do `ts-fsrs` e reproduz 50 vetores e os 4 cards do TypeScript; Markdown e LaTeX renderizam no desktop e no Android (aprovado pelo autor); o leitor de PDF com caneta funciona no emulador.
- **Decisões que mudam as próximas intents:** driver único sobre o SQLite empacotado (ADR-1); `FsrsKt` (GPL-3.0) descartada e `ts-fsrs` portado (ADR-6); biblioteca de Markdown única com bibliotecas de rede a bloquear na R4; id `com.luk3rr.mind`; zoom e persistência da tinta ficam para a R5.
- **Pendências humanas:** comparar a latência da caneta no tablet real (SM-5) e dar `git push` para a primeira execução da CI.
- **Estimativa:** a matriz de paridade tem 17 áreas e 115 canais; só workspaces, lista de itens e estudo estão parciais. A estimativa de 6 a 12 meses parciais segue de pé.
- **Próxima:** R3 (sincronização por LAN) e R4 (estudo no núcleo e na interface) podem começar em paralelo; M1 exige as duas.

## Retrospectiva da R4, primeira metade (2026-11-30)

- **Entregue:** o laço de estudo (Hoje, Estudar, Tempo e Estatísticas) no desktop e no emulador, gravando só numa cópia dos dados, com o núcleo Kotlin repetindo as respostas e as linhas gravadas pelo TypeScript e o Electron reabrindo as cópias. 21 canais, 125 testes no `core`, cobertura 97,6%.
- **Aprendido:** gravar só em pasta marcada (`.mind-kmp-data`) resolveu o risco de tocar nos dados reais; a pasta somente leitura precisa de textos próprios em cada tela; dicas de teclado não cabem no tablet; o consumo de CPU nas verificações pede `nice` e limite de workers.
- **Pendente do autor:** `git push` para a primeira CI; tablet real (NFR-1, NFR-8, latência da caneta).
- **Próximo:** R4b (`kmp-practice-notebook`, BL-24) e R3 (sincronização), que não dependem do tablet; R5 (leitor) depois do tablet.

## Retrospectiva da R4b (2026-12-02)

- **Entregue:** prática, pré-teste, caderno de erros, tópicos e a gestão de workspaces no app novo, com 24 canais reproduzidos contra o TypeScript (fixtures gravadas pelos handlers reais), o Electron reabrindo o que o Kotlin grava e cria (inclusive o banco de um workspace novo), e as telas no desktop e no emulador com aprovação visual. 159 testes no `core`, 52 no `data`, 72 de interface; cobertura 97,5%.
- **Aprendido:** gravar os cenários com UUID fixo depois da gravação permite repetir o que é aleatório; o JSON do card do caderno só bateu byte a byte porque os campos opcionais foram tratados como no TypeScript (`null` e ausente iguais na comparação); criar workspace é seguro porque as migrações do TypeScript viram código Kotlin e o esquema é comparado; telas com listas longas precisam de rolagem nos testes de interface.
- **Pendente do autor:** `git push` para a CI rodar as áreas novas (o Windows exercita arquivos de verdade pela primeira vez); tablet real (NFR-1, NFR-8, latência da caneta); memórias C2, C3 e C5 da R2.
- **Próximo:** R3 (sincronização por LAN) e BL-25 (filtros na tela Praticar); R5 (leitor) depois do tablet; a R6 traz a ingestão, a geração e as imagens das questões.

## Retrospectiva da R3 (2026-11-29)

- **Entregue:** sincronização por rede local entre aparelhos do app novo: especificação neutra do protocolo e do snapshot com vetores estáticos (`docs/sync-protocol.md`, `fixtures/sync/`), vetor de versões gravado na mesma transação de cada escrita, snapshot consistente (`VACUUM INTO`) aplicado de forma atômica com cópia de segurança, arquivos por hash, pareamento por código curto digitável (e QR) com prova HMAC, TLS 1.3 com certificado fixado, descoberta por mDNS e IP manual, telas Dispositivos, Parear e Conflito, aviso na Hoje e a emenda da M-9. Provada com dois dispositivos em um processo, com dois processos e com o `reopen.ts` abrindo o banco recebido no Electron; 10 testes instrumentados rodaram no emulador.
- **Aprendido:** o servidor TLS do Ktor CIO não aceita certificado de cliente, então o canal usa o JSSE com um HTTP mínimo (ADR-4 revisado); o emulador mostrou dois defeitos que a JVM esconde (ler o TLS byte a byte trava no Conscrypt; `NetworkInterface` pode vir nulo); um código de pareamento só é utilizável se puder ser digitado, e isso pedia um protocolo em que o segredo nunca vai pela rede.
- **Decisão do autor:** o código TypeScript não evolui até o corte; nenhum arquivo TypeScript mudou nesta intent.
- **Pendente do autor:** sincronizar de verdade com o tablet real pela rede local (T-8.4) e medir; `git push` para a CI (o Windows roda os testes de rede e de processos pela primeira vez).
- **Próximo:** M1 já tem R3 e R4; falta o tablet real. R5 (leitor com caneta) depois do tablet; BL-25 (filtros na tela Praticar); R6 traz a ingestão e a geração.

## Retrospectiva da intent kmp-sync-hardening (2026-11-30)

- **Entregue:** as pontas da R3: o motivo de uma troca que falhou (manual ou automática) fica no aparelho e aparece na tela Dispositivos e na Hoje; as cópias de segurança ficam em no máximo 5 por workspace; a tela de conflito mostra cards, questões e tentativas dos dois lados (campo opcional no protocolo, versão 1 compatível); abrir um workspace durante a troca espera a troca terminar, o que fecha a corrida que quebrava a busca automática no Windows.
- **Aprendido:** uma troca disparada pelo outro aparelho precisa deixar rastro: sem ele a falha de uma busca automática era invisível. Os testes que reabrem o banco em laço são tão perigosos para a troca quanto uma tela que o reabre.
- **Pendente do autor:** o teste com o tablet real (T-8.4 da R3).
- **Próximo:** R5 (leitor com caneta) depois do tablet; BL-25 (filtros na tela Praticar); R6 (ingestão e geração).

## Retrospectiva da intent kmp-practice-filters (2026-11-30)

- **Entregue:** a tela Praticar escolhe tópico, material e tipo (com a quantidade de questões de cada) e a mistura (como nos ajustes, nenhuma, por tópico, por material); o filtro vale para as questões e para as contagens. Só modelo e interface, sem mudar o núcleo.
- **Próximo:** sem o tablet, R6 (ingestão e geração) ou R5 sem a caneta.

## Retrospectiva da intent kmp-library-review (2026-11-30)

- **Entregue:** a biblioteca no app novo: 7 canais (`material:list`, `rename`, `setSubject`, `setChunkLabel`, `delete`, `chunks`, `search`) com as mesmas respostas e linhas do TypeScript, a busca BM25 com a mesma ordem e pontuação, a tela Biblioteca e o Electron reabrindo o que o Kotlin grava. Os cenários novos entraram só em `scripts/parity/`.
- **Aprendido:** o estado da análise é calculado do job, e um job em execução vira "interrompido" quando o núcleo do TypeScript abre, então a fixture grava os estados que a pessoa vê direto; SQL direto sobre o FTS5 foi mais simples que declarar a tabela virtual no SQLDelight; a revisão arrasta imagens, origem no PDF e validação das cargas, por isso a fatia foi dividida em três.
- **Próximo:** a revisão (`review:*` e `items:bulk`), depois a criação manual (`items:create`, `source:resolve`), depois as fatias com rede e IA da R6.


## Retrospectiva da intent kmp-review (2026-11-30)

- **Entregue:** a revisão no app novo: 9 canais (`review:list`, `get`, `approve`, `discard`, `approveAll`, `edit`, `discardApproved`, `restore` e `items:bulk`) mais `generation:list`, com as mesmas respostas e linhas do TypeScript (inclusive os contadores da geração e o texto gravado do item), a tela Revisão com filtro, lote, edição e trecho de origem, e o Electron reabrindo o que o Kotlin grava. Os cenários novos entraram só em `scripts/parity/`.
- **Aprendido:** a tela precisava escolher a geração, então a leitura `generation:list` entrou na intent (um cenário a mais no TypeScript); a edição devolve o JSON com as chaves na ordem do TypeScript para o texto gravado ser idêntico; o detekt pediu separar a validação da edição do serviço (`ReviewEdit.kt`).
- **Fora, de propósito:** editar imagens do item (R6c; a edição recusa `images`), criar item à mão (`items:create`) e `source:resolve`, que são a próxima intent.
- **Próximo:** a criação manual, depois as fatias com rede e IA da R6 (precisam de decisões do autor sobre provedor, chave e consentimento).

## Retrospectiva da intent kmp-authoring (2026-12-01)

- **Entregue:** `items:create` e `source:resolve` iguais ao TypeScript (mensagens, linhas do item e da execução sintética, a busca do trecho inteiro ou só do começo) e o formulário "Novo item" na Revisão; o Electron reabre o que o Kotlin grava.
- **Aprendido:** a normalização do trecho (NFKC, aspas, hífens, ligaduras) precisou do normalizador injetado do app; o cenário gravado passou a registrar origem, fonte e execução do item, para a paridade cobrir o que a revisão não via.
- **Fora, de propósito:** imagens (R6c) e importar planilhas.
- **Próximo:** imagens (R6c) ou, com decisões do autor sobre provedor, chave e consentimento, as fatias com rede e IA da R6.

## Retrospectiva da intent kmp-images (2026-12-01)

- **Entregue:** `image:get` igual ao TypeScript (data URL, tipo verificado, erro de imagem ausente), a leitura do arquivo da imagem sem aceitar caminho, e as imagens dos itens nas telas Estudar, Praticar (questão e correção) e Revisão, com a descrição quando a imagem falta.
- **Aprendido:** a decodificação é por plataforma (Skia no desktop, `BitmapFactory` no Android); a fixture do banco passou a trazer um arquivo de imagem real e o manifesto lista os arquivos que os testes copiam.
- **Fora, de propósito:** anexar (`image:put`), `image:stats`, `image:sweep` e editar as imagens de um item, que são a próxima fatia da R6c.
- **Próximo:** anexar e editar imagens, ou as fatias com rede e IA da R6 (decisões do autor).

## Retrospectiva da intent kmp-images-write (2026-12-02)

- **Entregue:** a leitura do cabeçalho das imagens (PNG, JPEG, GIF, WebP) igual ao TypeScript nos arquivos de teste, `image:put`, `stats` e `sweep`, imagens em `review:edit` e `items:create` (recusa de imagem não guardada, varredura das que sobram), o seletor de arquivo do sistema no desktop e no Android, o editor de imagens por campo e o espaço e a limpeza na Biblioteca.
- **Aprendido:** o JSON gravado das fixtures guarda as chaves em ordem alfabética, então o cenário passa `images` nessa ordem para o texto gravado bater; cada referência sai na ordem do esquema (hash, source, alt); a imagem precisa de peso na linha para o botão "Tirar" não ficar sem espaço.
- **Fora, de propósito:** recortar e girar a imagem (o campo `source` guarda o original, mas o editor ainda não o usa).
- **Próximo:** as fatias com rede e IA da R6 (decisões do autor) ou o leitor da R5 sem a calibração fina da caneta.

## Retrospectiva da intent kmp-import-sheets (2026-12-02)

- **Entregue:** importar planilhas de cards e questões (CSV, XLSX e .zip com imagens) com prévia, paginação, repetidas, tópicos novos, confirmação e templates, iguais ao TypeScript nos 21 arquivos de teste; a tela Importar e os seletores de arquivo do desktop e do Android; o template escrito aqui é lido pelo código do Electron.
- **Aprendido:** o separador do CSV é adivinhado como no Papa Parse, e um arquivo curto com a última linha vazia cai na vírgula (o TypeScript faz igual); o XLSX foi lido e escrito à mão sobre `java.util.zip` (sem Apache POI), com os números escritos como o JavaScript os escreve; os arquivos de imagem das fixtures precisam de `-text` no `.gitattributes`.
- **Fora, de propósito:** `assist:*` (ajuda do modelo) e `selection:*`, que dependem do cliente do modelo.
- **Próximo:** backup e exportação do workspace, depois configurações, chave e consentimento (OpenRouter) e o cliente do modelo.

## Retrospectiva da intent kmp-backup (2026-12-02)

- **Entregue:** exportar e importar o backup de um workspace (`workspace:export` e `workspace:import`) com o arquivo igual ao do Electron: o backup real e 9 arquivos recusados ou feitos à mão dão o mesmo código, mensagem, nome (com sufixo), linhas e arquivos; o backup escrito aqui é importado pelo código do Electron; "Exportar" e "Importar backup" na lista de workspaces, com os seletores do desktop e do Android.
- **Aprendido:** o backup passa por origem e destino de bytes (sem caminho nem arquivo inteiro na memória); o leitor de zip do TypeScript só lê bem entradas comprimidas em fluxo, então os arquivos feitos à mão são comprimidos e os `.zip` do backup só têm a presença comparada no teste de determinismo (a compressão varia com a versão do zlib); o banco de uma versão mais antiga é migrado ao importar.
- **Fora, de propósito:** nada: a área 1 da matriz fica completa.
- **Próximo:** configurações, chave e consentimento (OpenRouter, como hoje) e o cliente do modelo.

## Retrospectiva da intent kmp-settings (2026-12-02)

- **Entregue:** as configurações do provedor (`settings:get`, `save`, `clearKey`, `setConsent`, `getCost`, `refreshModels` e `testConnection`) iguais ao TypeScript, com o cofre da chave em arquivo cifrado (AES-256-GCM) no formato do Electron, lido nos dois sentidos, o cliente HTTP da JVM e a tela Configurações.
- **Aprendido:** a tela de configurações do Electron usa o relógio real, então o script de fixtures congela `Date`; o mês dos custos vai de um instante UTC ao seguinte; um arquivo de chave danificado vale "sem chave"; o `.gitattributes` e o determinismo precisam tratar arquivos cifrados (IV aleatório) como "só a presença".
- **Fora, de propósito:** o cliente do modelo que usa a chave (geração, análise e chat), que é a próxima intent.
- **Próximo:** o cliente do modelo (OpenRouter), a ajuda do modelo e a geração e verificação de itens.

## Retrospectiva da intent kmp-model-client (2026-12-02)

- **Entregue:** o cliente do OpenRouter (esquema JSON com plano B no prompt, nova tentativa em respostas ocupadas e em respostas inválidas), a guarda de chave, consentimento e limite mensal, o registro de custos em `app.db` e `assist:improve` igual ao TypeScript em 16 passos e nas mensagens enviadas; "Ajuda do modelo" (melhorar, corrigir, ajustar) no Novo item.
- **Aprendido:** o modelo roteirizado do TypeScript é a referência dos testes (o Kotlin o repete), o custo sem valor informado vem do preço do catálogo e o relógio do núcleo define o mês do limite.
- **Fora, de propósito:** ajuda também na edição de itens da Revisão; geração, análise e chat, que usam o mesmo cliente.
- **Próximo:** importar PDF, Word, Markdown e web (PDFBox e Tesseract).

## Retrospectiva da intent kmp-ingest-text (2026-12-02)

- **Entregue:** `material:import` para `.md`, `.markdown` e `.txt` em segundo plano (material, tarefa e trechos iguais ao TypeScript em 20 passos, inclusive recusas por extensão, UTF-8 e arquivo sem texto), o nome do arquivo limpo como lá, o arquivo original guardado no workspace e "Adicionar arquivo" na Biblioteca, que se atualiza até o material ficar pronto.
- **Aprendido:** as expressões regulares de JavaScript (`\s`, `split` com lookbehind) foram reescritas à mão para não depender da JVM; o TypeScript dispara a análise de todo material novo, então o cenário usa um provedor que exige consentimento; o relógio congelado deixa as linhas das tarefas iguais.
- **Fora, de propósito:** PDF, Word, páginas da web e OCR; analisar o material (a intent seguinte); abrir o original.
- **Próximo:** a análise dos trechos (papéis, unidades, disciplina) e a busca por embeddings, depois PDF e Word.

## Retrospectiva da intent kmp-analysis (2026-12-02)

- **Entregue:** `material:analyze` e a análise automática depois de importar (janelas de 12 trechos com sobreposição de 2, três por vez, novas tentativas em falhas do provedor, retomada só do que falta), com papéis, unidades, disciplina, tarefas e mensagens iguais ao TypeScript em 26 passos; tarefas deixadas abertas por uma execução anterior viram `INTERRUPTED`; "Analisar" e "Analisar de novo" na Biblioteca.
- **Aprendido:** importação e análise dividem um executor de tarefas de uma thread só; um material recém-lido pede uma consulta a mais da tela, porque a análise automática entra logo depois.
- **Fora, de propósito:** avisos de chave ou limite na Biblioteca; busca por embeddings.
- **Próximo:** PDF e Word (PDFBox e Tesseract) e páginas da web; depois embeddings, geração e verificação de fonte.

## Retrospectiva da intent kmp-ingest-documents (2026-12-02)

- **Entregue:** importar PDF (PDFBox, desktop) e Word (leitor próprio, desktop e Android) com os mesmos materiais, trechos, avisos, tarefas e recusas que o TypeScript nos arquivos gravados.
- **Aprendido:** o PDFBox precisa de um limiar de espaço maior para não tratar cada linha como parágrafo; o texto de PDFs reais pode diferir do MuPDF na ordem e nos parágrafos.
- **Fora, de propósito:** OCR de PDF escaneado (Tesseract), páginas da web, abrir o original e progresso por página enquanto lê.
- **Próximo:** OCR com Tesseract e páginas da web.

## Retrospectiva da intent kmp-ingest-web (2026-12-02)

- **Entregue:** `material:importUrl` (Readability4J e jsoup) com os mesmos materiais, trechos, redirecionamentos e recusas que o TypeScript nos 14 endereços gravados; "Adicionar página da web" na Biblioteca.
- **Corrigido:** vários arquivos importados de uma vez podiam terminar fora de ordem desde a intent de PDF e Word; agora um material é lido por vez.
- **Aprendido:** o Readability4J mantém o título repetido que o Readability do Mozilla retira, e a regra foi reescrita aqui; o commit de PDF e Word quebrou o CI porque bytes comprimidos nas fixtures variam com o zlib.
- **Próximo:** OCR com Tesseract embutido (M-28).

## Retrospectiva da intent kmp-ocr (2026-12-02)

- **Entregue:** PDF escaneado lido pelo Tesseract embutido (português e inglês), com a confiança média e as mesmas recusas do TypeScript; nada a instalar.
- **Aprendido:** o motor é outro (nativo em vez de WebAssembly), então o texto e a confiança não são comparados caractere a caractere, só os termos do arquivo escaneado de teste.
- **Fora, de propósito:** OCR no Android; progresso por página enquanto lê.
- **Próximo:** abrir o original, busca por embeddings, geração e verificação de fonte.

## Retrospectiva da intent kmp-generation (2026-12-02)

- **Entregue:** gerar cards e questões a partir de um material ou dos erros de um tópico, com as mesmas mensagens ao modelo, descartes e linhas gravadas que o TypeScript, e a tela Gerar (com "Treinar" nos tópicos das Estatísticas).
- **Aprendido:** as chamadas ao modelo gravadas e repetidas mensagem a mensagem acham diferenças de ordem entre lotes que os testes de linhas não achariam; a tela Revisão não relia as gerações ao voltar a ela, e agora relê.
- **Fora, de propósito:** gerar a partir de uma seleção no leitor (`selection:*`), que depende do leitor (R5).
- **Próximo:** abrir o original, seleção, busca por embeddings, leitor (R5) e chat (R7).

## Retrospectiva da intent kmp-open-original (2026-12-02)

- **Entregue:** "Abrir original" na Biblioteca, com as recusas do TypeScript (material, arquivo ausente ou fora da pasta, falha do sistema).
- **Aprendido:** no Linux o `java.awt.Desktop` não serve para abrir arquivos; usa-se o `xdg-open`. A abertura real num visualizador não é testada automaticamente.
- **Próximo:** busca por embeddings, leitor (R5), seleção e chat (R7).

## Retrospectiva da intent kmp-chat (2026-12-02)

- **Entregue:** o chat com os materiais (R7), com citações verificadas, histórico e a tela Chat; uma fonte abre os trechos do material.
- **Aprendido:** o teste de paridade compara números com tolerância, então um custo pequeno não gravado só aparece na soma do mês; um canal fora da lista `IMPLEMENTED` é pulado em silêncio.
- **Fora, de propósito:** busca semântica e "Ver no PDF".
- **Próximo:** leitor (R5), busca semântica, empacotamento e migração (R8).

## Retrospectiva da intent kmp-cutover (2026-12-03)

- **Entregue:** o Electron saiu do repositório; o app em Kotlin usa a pasta de dados do MIND, o pacote `mind` e as ferramentas do repositório; a documentação descreve o app novo.
- **Aprendido:** a conferência por nome dos canais não bastava. A revisão tela por tela achou o que faltava em Estudar, Hoje, Biblioteca, no cronômetro e na atualização de bancos de versões anteriores (M-34).
- **Pendente:** a caneta no tablet (BL-19, M-27) e a busca semântica (BL-31).

## Retrospectiva da intent sync-format-conversion (2026-12-05)

- **Entregue:** o formato do banco do workspace preparado para a sincronização contínua (BL-42, parte 1): identificador global, registro de mudanças, apagamento por marca, fatos de aprovação, desfazer por horário e aparelho, cópia antes de converter.
- **Aprendido:** o filtro da marca tirou a cobertura de índices e só a medição contra o código anterior mostrou (M-44).
- **Próxima:** BL-43 (backup do planejamento); depois a fusão e troca incremental do BL-42.

## Retrospectiva da intent book-library (2026-12-07)

- **Entregue:** o Acervo (BL-61, fase 1, desktop): catálogo dos PDFs de uma pasta do aparelho em `acervo.db`, varredura que só relê o que mudou, capa e título (Calibre quando houver), leitor só de leitura com estado por livro, e o PDF aberto direto do arquivo, sem carregar o arquivo inteiro na memória.
- **Aprendido:** um PDF de centenas de MB abre e desenha a primeira página com 96 MB de heap quando o PDFBox lê do arquivo e não de um vetor de bytes; o teste com processo filho de heap limitado é o que prova isso.
- **Próxima:** BL-62 (backup do `acervo.db`) e BL-63 (Acervo no Android e sincronização do catálogo).
