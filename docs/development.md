# Desenvolvimento do MIND

O MIND em Kotlin Multiplatform (Compose Multiplatform), para Linux, Windows e Android. Substituiu o app em Electron,
que continua no histórico do git até o commit `546ad9c`.

## Módulos

| Módulo       | Papel                                                                       |
| ------------ | --------------------------------------------------------------------------- |
| `core`       | Código comum: contrato, regras e portas. Sem SQLite, Compose nem plataforma |
| `data`       | Adaptadores de banco (SQLDelight e SQLite empacotado)                       |
| `ui`         | Telas Compose compartilhadas                                                |
| `desktopApp` | Janela desktop (Linux e Windows)                                            |
| `androidApp` | App Android                                                                 |

## Requisitos

- JDK para rodar o Gradle (o JDK 21 do projeto é baixado pelo Gradle sozinho).
- Android SDK com a plataforma 37.0 (`sdkmanager "platforms;android-37.0"`); aponte `sdk.dir` em
  `local.properties`, na raiz (arquivo ignorado pelo git) ou defina `ANDROID_HOME`.

## Comandos

Da raiz do repositório, pelo `Makefile` (`make help` lista todos):

| Comando              | O que faz                                                              |
| -------------------- | ---------------------------------------------------------------------- |
| `make run`           | abre a janela desktop com os seus dados (`~/.config/mind`)             |
| `make run-dev`       | abre uma janela com pasta de dados nova e vazia (`build/dev-run`)      |
| `make quality`       | conta os problemas de código (formato, imports, detekt e compilador)   |
| `make check`         | cabeçalhos, Spotless, detekt, testes, cobertura e os builds            |
| `make test`          | só os testes                                                           |
| `make fmt`           | formata os arquivos Kotlin                                             |
| `make package`       | gera o `.deb`                                                          |
| `make install-deb`   | gera o `.deb` e o instala (ou reinstala) nesta máquina                 |
| `make android`       | instala no emulador ou no aparelho ligado (`adb devices`) e abre o app |
| `make device-test`   | testes instrumentados no aparelho ou emulador                          |
| `make licenses`      | relatório de licenças em `desktopApp/build/reports/licenses/`          |
| `make install-hooks` | liga o pre-commit (cabeçalhos, estilo, formato, detekt e avisos)       |
| `make clean`         | remove a saída do build                                                |

Os alvos chamam o `./gradlew` da raiz; dá para rodar o Gradle direto se preferir.
`make android` usa o `adb` do PATH (ou `make android ADB=~/Android/Sdk/platform-tools/adb`).

## Instaladores

Os instaladores levam o runtime Java, as bibliotecas nativas e o OCR; nada mais precisa ser instalado. Cada um é
gerado no próprio sistema:

| Comando (na raiz)                           | Saída em `desktopApp/build/compose/binaries/main/` |
| ------------------------------------------- | -------------------------------------------------- |
| `./gradlew :desktopApp:packageDeb`          | `deb/mind_<versão>_amd64.deb` (Linux)              |
| `./gradlew :desktopApp:packageMsi`          | `msi/mind-<versão>.msi` (Windows, por usuário)     |
| `./gradlew :desktopApp:createDistributable` | `app/mind/`, o app sem instalador                  |

O pacote do Linux se chama `mind` (instala em `/opt/mind`). Depois do jpackage, `scripts/fix-deb.sh` completa o
`.deb` (nome no menu, `StartupWMClass` para o ícone da janela e o arquivo de copyright). Os dois instaladores levam as
licenças em `resources/legal`.

Para publicar uma versão: `mind.version` em `gradle.properties` igual à tag, e uma tag anotada `v<versão>` cuja
mensagem vira as notas da release (workflow `release.yml`; disparado à mão, só gera os instaladores). O CI gera os
dois instaladores como artefatos e instala, roda e remove o `.deb`. Antes disso, roda o app empacotado com `--self-test <pasta fixtures>`, que sem
abrir janela importa os arquivos de exemplo (com OCR), desenha uma página, exporta um backup e pareia dois aparelhos
pelo próprio computador: é o que mostra um módulo Java ou uma biblioteca que faltou no pacote.

### APK do Android

A release leva também o `MIND.apk` (`:androidApp:assembleRelease`, sem R8). O `versionName` é `mind.version` e o
`versionCode` sai dela (`1.2.3` vira `10203`), porque o Android só instala por cima de um `versionCode` menor. A
assinatura usa sempre a mesma chave, que fica fora do repositório; sem ela o Android recusa atualizar o app e a única
saída seria desinstalar (perdendo os dados do aparelho). O build lê a chave destas variáveis de ambiente:

| Variável                         | O que é                                                     |
| -------------------------------- | ----------------------------------------------------------- |
| `MIND_ANDROID_KEYSTORE`          | caminho do keystore PKCS12                                  |
| `MIND_ANDROID_KEYSTORE_PASSWORD` | senha do keystore                                           |
| `MIND_ANDROID_KEY_ALIAS`         | alias da chave                                              |
| `MIND_ANDROID_KEY_PASSWORD`      | senha da chave (opcional; num PKCS12 é a mesma do keystore) |

Sem `MIND_ANDROID_KEYSTORE`, `assembleRelease` gera `androidApp-release-unsigned.apk` e o `assembleDebug` segue com a
chave de depuração da máquina (a do CI muda a cada execução). No GitHub, o `release.yml` monta o keystore a partir dos
secrets `MIND_ANDROID_KEYSTORE_BASE64` (o arquivo em base64), `MIND_ANDROID_KEYSTORE_PASSWORD` e
`MIND_ANDROID_KEY_ALIAS`, confere a assinatura com o `apksigner` e anexa o `MIND.apk`. Disparado à mão com o campo
`tag` (por exemplo `v1.2.0`), ele gera só o APK, do ramo escolhido, e o anexa à release que já existe, desde que
`mind.version` seja a mesma da tag.

## Aparência

O app abre no tema escuro. Em Configurações, "Aparência" troca para o claro ou para o do sistema; a escolha vale para o aparelho.

## Atalhos

Ctrl+S (⌘S) abre "Ir para": digite parte do nome da seção, escolha com as setas e confirme com Enter.

## O que o app lembra

No desktop, o app reabre a janela como foi deixada e volta à pasta de dados, ao workspace e à seção da última vez. Isso
fica em `mind-session.properties`, na pasta de configuração do usuário (fora da pasta de dados); apagar o arquivo
faz o app abrir como na primeira vez. Com `MIND_DATA_DIR`, só vale o que foi lembrado daquela pasta. `MIND_CONFIG_DIR` troca a pasta de configuração
(onde fica esse arquivo); o `make run-dev` a usa para não mexer no que o app instalado lembra.

## Pasta de dados e segurança

No desktop o padrão é `~/.config/mind` (`%APPDATA%\mind` no Windows), ou `MIND_DATA_DIR`; no Android é `files/mind`.
O app **só grava numa pasta liberada** (arquivo `.mind-kmp-data`): uma pasta sem a marca abre somente leitura, e a
marca só é criada depois que você confirma na tela. Um workspace de uma versão anterior (inclusive o do app em
Electron) não abre só para leitura: ao escolhê-lo, o app pede essa confirmação, copia o banco e o converte. Sem dados antigos, abra a pasta vazia (ou inexistente) e use
"Começar do zero nesta pasta". Um banco de uma versão anterior é atualizado quando a pasta está liberada. O app só abre
uma porta de rede enquanto a sincronização está ligada (veja abaixo); o Android declara apenas a permissão `INTERNET`.

O planejamento de estudos fica em `planning.db`, na raiz da pasta de dados, e só é criado na primeira gravação. Ele
não entra no backup de workspace (que é por workspace) e vai para todo aparelho pareado quando a sincronização está
ligada. Tem backup próprio, no
menu "Mais" do Ciclo: um `.zip` com `manifest.json` (formato `mind-planning`) e `planning.db`. Importar substitui o
planejamento inteiro, depois de mostrar o que há aqui e no arquivo; antes, o atual é guardado em `planning-backups/`,
na pasta de dados (ficam as 5 cópias mais recentes feitas ao importar). Um planejamento que não passa na conferência
do banco é copiado como está (`.db`) e também pode ser substituído. Antes de converter o `planning.db` para um formato
novo, o app guarda na mesma pasta uma cópia, no formato do backup, que não é apagada. `planning-import/` é a área de
exame de um arquivo antes da confirmação. No Android as cópias ficam na área privada do app.

As migrações do esquema ficam em `data/migrations`; uma migração publicada nunca é editada.

## Telas

A Biblioteca mostra os materiais como capas (a primeira página do PDF), filtrados por tags, adiciona arquivos PDF (só no desktop; o escaneado é lido por OCR embutido), Word, texto e Markdown e páginas da web (lidos em segundo plano), analisa-os com o modelo (sozinha depois de importar, quando há chave, consentimento e limite; ou em "Analisar"), abre o arquivo original no programa do sistema (só no desktop), busca nos trechos, mostra os trechos em páginas e corrige o papel e o início de unidade de cada um . Em um PDF, "Abrir" abre o leitor (só no desktop): páginas uma a uma ou em rolagem contínua, zoom (botões ou Ctrl com a roda), busca sem distinguir acentos, retomada na última página e o trecho citado marcado quando se chega por "Ver no PDF" (Estudar, Revisão, Caderno, Prática e Chat); o PDF também abre em janela própria ("Abrir em nova janela", no cartão, no leitor e ao lado de "Ver no PDF"), uma por material, sem pausar o cronômetro quando o foco passa para ela; em "Marcar trecho", arraste sobre a página para criar um card das linhas marcadas (com a fonte), copiar o texto, recortar a área como imagem de um card ou questão novo (ou anexá-la a um campo de um item que já existe), ou "Gerar com o modelo" (cards ou questões do trecho, com custo estimado, em rascunhos que você salva, edita ou descarta). Em Gerar, cria cards ou questões a partir de um material (ou dos erros de um tópico, com "Treinar" nas Estatísticas): disciplina, páginas, tipo, quantidade, tópico, instruções, variações e custo estimado; acompanha as gerações, mostra o que foi descartado e por quê, cancela e leva à revisão. No Chat, pergunte aos materiais: a resposta vem só dos trechos encontrados, com as citações conferidas, e cada fonte tem "Ver trecho" e, em um PDF, "Ver no PDF", o mesmo par que a busca, o Estudar, o Praticar, a Revisão e o Caderno oferecem. A Revisão lista as gerações com o que falta revisar e, em cada uma, aprova, descarta, restaura, edita (texto, tópico, alternativas e resposta) e age em lote nos itens, com o trecho de origem à vista; as imagens dos itens aparecem nas telas Estudar, Praticar e Revisão (um clique as amplia) e dá para anexá-las, tirá-las, legendá-las, reordená-las, substituí-las, recortar as bordas e girá-las (o original é guardado) ao editar um item ou criar um novo (o arquivo vem do seletor do sistema; no desktop também dá para arrastá-lo para o campo ou colar com Ctrl+V); as imagens que nenhum item usa são apagadas sozinhas quando o workspace é aberto (as de menos de 1 hora ficam). Enquanto faltar a chave ou o consentimento, um aviso leva a um passo a passo (chave e modelos, depois privacidade), que pode ficar para depois. Em Configurações, a chave do OpenRouter (variável `OPENROUTER_API_KEY` ou arquivo cifrado na pasta `ai`, no formato da versão anterior), os modelos, o limite mensal, o consentimento de enviar trechos ao provedor e os custos por mês. Em "Novo item", "Ajuda do modelo" (melhorar, corrigir, ajustar), também ao editar um item, compara o seu texto com a proposta palavra por palavra e só aplica o campo que você pegar, ou tudo com "Usar tudo". Na lista de workspaces, "Exportar" grava o backup do workspace (um .zip com o banco e os arquivos) e "Importar backup" faz um workspace novo de um .zip, no mesmo formato da versão anterior. Em Revisão, "Importar planilha" lê um .csv, um .xlsx ou um .zip com as imagens, mostra a prévia linha a linha (erros, repetidas, tópicos novos) e só grava depois da confirmação; os templates saem em CSV ou Excel. "Novo item" cria um card ou uma questão à mão, com tópico e a fonte conferida no material. Os campos de tópico sugerem os que já existem enquanto você digita ("Ver todos" lista todos), e os menus com muitas opções têm um campo para filtrá-las. Os materiais aparecem todos numa grade com rolagem e filtro pelo nome; as outras listas longas (gerações, itens de uma geração, erros, tópicos, progresso por material e chamadas pagas) têm busca e páginas, e cada tópico das Estatísticas mostra o acerto e leva aos itens dele. As Estatísticas têm a meta diária de cards (editável ali), gráficos de retenção e de atividade em 30 dias, o tempo de estudo em 7 ou 30 dias (gráfico por fonte e divisão por tópico e material) e os tópicos para reforçar; apontar ou tocar num dia do gráfico diz os números, e "Ver em tabela" os lista. Em Itens ficam todos os cards e questões do workspace, em páginas de 20, com filtros por situação, tipo, origem, material e tópico, busca sem distinguir acentos, edição e ações em lote (tópico, aprovar, restaurar, descartar). Estudar e Praticar têm filtros por tópico, material e tipo (lembrados entre sessões) e a escolha de como misturar os grupos. No Estudar e no Praticar, com a resposta à vista, dá para editar o item ali mesmo ou descartá-lo. Hoje, Estudar (teclado no desktop: espaço mostra a resposta, 1 a 4 avaliam), Praticar (A a D, Enter e setas no
desktop), Caderno, Tempo e Estatísticas (com os tópicos e o pré-teste de cada material), mais a gestão de
workspaces (criar, renomear e excluir digitando o nome). Menu lateral a partir de 840 dp e, abaixo disso, abas embaixo que deslizam
de lado. O menu lateral tem o ícone do app, o workspace aberto (a lista troca de workspace ou volta ao gerenciamento),
Configurações no rodapé e o botão que o recolhe para só ícones. Telas que são etapas da mesma tarefa dividem uma
entrada, em abas: Biblioteca (Materiais, Itens), Gerar (Gerar, Revisão), Estudar (Cards, Questões, Caderno de erros),
Estatísticas (Desempenho, Tempo), Configurações (Geral, Dispositivos) e Plano (Ciclo, Tarefas). No Plano, os
assuntos formam uma fila avançada à mão, com uma faixa no topo do app; cada assunto tem um quadro com raias e tarefas (os cards se arrastam entre as raias e dentro delas, com o mouse ou a caneta, ou com o dedo depois de um toque longo; "Mover para" faz o mesmo sem arrastar),
o Ciclo mostra todos com o progresso e Tarefas lista todas por estado, com filtros combinados. Sob a janela larga, a
barra de status mostra
a versão, se o provedor tem chave, o cronômetro em andamento, a troca de tema e o "Ir para" (Ctrl+S). Em Configurações,
"Aparência" escolhe o tema e o tamanho do texto. O padrão visual (cores, letra, componentes e adaptação
ao tablet) está em [guides/style-guide.md](guides/style-guide.md). As dicas de teclado só aparecem no desktop; no tablet todo botão existe.

**Tempo de estudo.** A leitura conta enquanto o leitor (ou o texto de um material) está à vista e a janela ativa; rolagem, toque, caneta, mouse e teclado são atividade. Sem atividade, a contagem vai até o limite (10 minutos na leitura, por aparelho; 2 minutos em cards e questões, por workspace) e pausa; na volta, o app oferece somar o resto (até 1 hora; nada se o computador dormiu). Sair da tela ou tirar o foco da janela pausa na hora. Os livros do Acervo contam igual, com ou sem workspace aberto: o tempo deles fica no `acervo.db`, sincroniza com o catálogo e aparece como leitura em Hoje, Tempo e Estatísticas de qualquer workspace (o backup de workspace não o leva). O leitor mostra lado a lado a leitura de hoje (todos os documentos do workspace e os livros) e quanto dela foi neste documento, com o motivo quando a contagem está parada; no modo leitura, o menu mostra os mesmos dois tempos e o nome do documento. Só um cronômetro conta por vez, e o intervalo aberto é gravado a cada 30 segundos. Em Tempo ficam todos os intervalos, os mais novos primeiro ("Mostrar mais"), e cada um pode ter a duração corrigida ou ser apagado. A regra está em `core/.../time/TimeEngine.kt`; o que a interface informa, em `ui/.../StudyPresence.kt`.

## Versão e aviso de nova versão

A versão do app é `mind.version` em `gradle.properties`: vai para os instaladores e para o app. O app instalado no
desktop consulta a última release do projeto no GitHub (um GET anônimo) 10 s depois de aberto e a cada 24 h, e avisa
quando há uma mais nova; a instalação é manual. Dá para desligar em Configurações. Ao rodar pelo Gradle não há
verificação automática (`MIND_UPDATE_CHECK=1` liga, `0` desliga).

## Sincronização por rede local (R3)

Aparelhos com o app aberto trocam, pela rede local e sem nuvem nem conta, o que mudou em cada workspace (mais as
imagens, por hash) e juntam os dois lados linha a linha; um aparelho que ainda não tem o workspace recebe uma cópia
inteira. A tela **Dispositivos** liga a sincronização, pareia (código curto de 12 caracteres e QR code), escolhe quais
workspaces vão para cada aparelho e sincroniza; não há escolha de versão. Quando duas cópias mexeram na mesma linha,
vale a mudança mais nova, e o que foi apagado continua apagado. Antes de uma troca alterar algo que já existia, o app
grava uma cópia em `sync-backups/` dentro do workspace (ficam as 5 mais novas). Relógios que diferem em mais de 5
minutos recusam a troca. "Histórico", na tela Dispositivos, lista as trocas com mudanças ou falha (`sync/history.json`, as 200 mais
recentes, só neste aparelho). O planejamento de estudos é trocado com todo aparelho pareado, sem escolha, com as
mesmas regras (cópias em `sync-backups/`, na pasta de dados). A troca acontece pelo botão ou quando um aparelho
pareado aparece na rede: não é ao vivo. Os arquivos originais dos materiais não vão, e as telas abertas não se
atualizam sozinhas. Importar um backup (de workspace ou do planejamento) não desfaz o que os outros aparelhos já têm:
na troca seguinte a versão mais nova deles volta.

Antes de converter um workspace para um formato novo, o app grava uma cópia do banco em `format-backups/`, dentro da
pasta do workspace, e não a apaga; sem a cópia, nada é convertido. O arquivo `writer-id`, na pasta de dados, é o
identificador com que as mudanças deste aparelho são registradas.

- O protocolo e as regras da fusão estão em [sync-protocol.md](sync-protocol.md), com vetores de teste em
  `fixtures/sync/vectors.json`; qualquer implementação que passe nos vetores conversa com esta.
- Canal: HTTPS com TLS 1.3, certificado de cada aparelho fixado pela impressão digital (nada de autoridades do
  sistema). O segredo do pareamento nunca vai pela rede: cada lado manda uma prova HMAC amarrada aos dois certificados.
- A porta só abre com a sincronização ligada (tenta a 47653; usa outra se estiver ocupada) e o aparelho só se anuncia
  por mDNS nesse período. A chave do provedor de IA, o consentimento e as configurações do aparelho nunca saem dele:
  o estado da sincronização fica em `sync/state.json` e a identidade em `sync/identity.*`, fora dos bancos trocados.
- Se o IP do aparelho mudar, a descoberta por mDNS o reencontra; sem mDNS, informe o endereço na tela Dispositivos.
- Provas: `SyncIntegrationTest` (dois aparelhos em um processo) e `TwoProcessSyncTest` (dois processos).

## Referências da versão anterior

As fixtures de `fixtures/parity/` foram gravadas pelo app em Electron e são repetidas nos testes: mudar uma delas é
mudar de propósito o comportamento do app.

## Regras

- Código, comentários e commits em inglês; textos ao usuário em pt-BR.
- Todo arquivo `.kt` e `.kts` começa com o cabeçalho `Filename`, `Created on` e `Author`
  (verificado por `scripts/check-headers.sh`).
- Cobertura mínima de 80% de linhas no `core` (Kover).
- O CI envia a análise e a cobertura ao SonarCloud (projeto `luk3rr_MIND`); a análise automática do site fica desligada.
- Dependências novas precisam de licença compatível com AGPL-3.0.
