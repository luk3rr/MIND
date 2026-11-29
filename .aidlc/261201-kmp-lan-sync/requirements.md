# Requisitos — kmp-lan-sync

## Original request
Abrir a R3 do roadmap (BL-17): sincronização por rede local entre dispositivos do app multiplataforma (desktop e Android), com protocolo e snapshot especificados de forma neutra e vetores de teste, vetor de versões, pareamento por QR, TLS com certificado fixado, descoberta por mDNS com IP manual, tela de escolha em caso de conflito e emenda da M-9. Primeiro entre dois processos desktop; o teste com o tablet real é o último passo. O app novo grava só numa cópia dos dados; chave do provedor, consentimento e configurações do dispositivo nunca sincronizam.

## 1.1 Intent & stakeholders

**Intenção, em termos de produto.** Hoje cada dispositivo tem a sua cópia dos dados de estudo. O estudante quer estudar no tablet e no PC e ver o mesmo progresso nos dois, sem nuvem e sem conta: os aparelhos conversam direto pela rede local, quando os dois apps estão abertos. Esta intent entrega a sincronização no app multiplataforma, provada entre dois processos desktop; o teste com o tablet real é o passo final, humano. [src: BL-17, roadmap R3]

**Escopo de dados.** Troca-se um *snapshot* consistente por workspace mais os arquivos por hash, com um vetor de versões por workspace. O estudante liga a sincronização workspace a workspace; o registro de workspaces (nomes) acompanha. A chave do provedor de IA, o consentimento e as configurações do dispositivo nunca saem do aparelho. [src: Q3 de 1.1, roadmap]

**Conflito.** Quando os dois lados mudaram desde a última troca, uma tela mostra os dois dispositivos (data da última mudança e contagens) e o estudante escolhe qual versão manter, por workspace; a versão descartada fica como cópia de segurança local. Premissa: um dispositivo em uso por vez. [src: Q2 de 1.1; a cópia de segurança é suposição A2]

**Segurança.** Só rede local; o app só abre porta com a sincronização ativada (emenda da M-9); pareamento por QR; canal TLS com certificado fixado; descoberta por mDNS com IP manual como alternativa. O protocolo e o formato do snapshot são especificados de forma neutra, com vetores de teste, para o transporte ser trocável. [mem: M-9]

**Usuário.** O estudante, único usuário, no desktop e no tablet. [src: R4 § 1.1]

**Dados e convívio.** O app novo grava só na pasta própria (cópia dos dados do Electron, marcada pelo app); o Electron não sincroniza e continua sem abrir porta. O banco sincronizado precisa abrir de volta no núcleo do Electron. [src: ADR-2, M-9]

**Medidas de sucesso.**

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Dois processos desktop pareados convergem: bancos do workspace com o mesmo conteúdo depois da troca, em ambos os sentidos | teste de integração com dois processos em pastas temporárias |
| SM-2 | O protocolo e o snapshot cumprem os vetores de teste da especificação neutra | vetores em `fixtures/` repetidos pelo Kotlin |
| SM-3 | O banco recebido por sincronização abre no núcleo do Electron | `reopen.ts` estendido |
| SM-4 | Dispositivo não pareado, certificado diferente do fixado ou sincronização desligada não recebem nem enviam dados, e sem sincronização ativa não há porta aberta | testes de rejeição e verificação de portas |
| SM-5 | Chave do provedor, consentimento e configurações do dispositivo nunca aparecem no snapshot | teste sobre o conteúdo exportado |

**Restrições de partida.** AGPL-3.0 [mem: M-6]; código, comentários e commits em inglês, textos ao usuário em pt-BR, cabeçalho nos arquivos de código [mem: M-8]; dados fora da instalação [mem: M-10]; testes só em cópias temporárias [mem: M-21]; artefatos sem mensagens literais [mem: M-19].

**Fora desta intent.** Sincronização pela internet ou nuvem; fusão linha a linha de conflitos; iOS e web; teste no tablet real (passo humano final).

**Partes interessadas.**

| Papel | Quem | O que quer |
|---|---|---|
| Decide | o autor do app (também estudante) | o mesmo progresso nos dois aparelhos, sem perder dados |
| Afetado | o mesmo | continuar usando o Electron sem mudança |

**Suposições.**

- A1: o vínculo por workspace guarda, por par de dispositivos, se a sincronização está ligada (confirmada em 1.4).
- A2: a versão descartada num conflito vira cópia de segurança local (confirmada em 1.4).

## 1.3 Feasibility & Constraints

**Veredito: viável (go).** Tudo roda em JVM e Android com bibliotecas conhecidas; a parte nova e arriscada é segurança e consistência, não tecnologia. [src: Q1 a Q3 de 1.3]

**Decisões de viabilidade.**

| Tema | Decisão |
|---|---|
| Canal | TLS 1.3 do JSSE (revisado no UNIT-4; o Ktor CIO não aceita certificado de cliente); certificado auto-assinado por dispositivo, gerado com BouncyCastle; o protocolo fica atrás de uma interface de transporte trocável |
| Pareamento | O QR leva endereço, impressão digital do certificado e segredo de uso único; o mesmo conteúdo aparece como texto digitável (desktop sem câmera, teste de dois processos) |
| Descoberta | JmDNS no desktop e NsdManager no Android, atrás de uma interface comum; IP manual sempre disponível |
| Snapshot | Cópia consistente do SQLite por backup (sem parar o app), mais arquivos por hash |

**Registro de restrições.**

| ID | Restrição |
|---|---|
| C-1 | Sem porta aberta com a sincronização desligada; só rede local [mem: M-9] |
| C-2 | Chave do provedor, consentimento e configurações do dispositivo nunca no snapshot [mem: M-9] |
| C-3 | O app só grava na pasta marcada; o banco recebido precisa abrir no Electron [mem: ADR-2] |
| C-4 | Núcleo sem dependência de JVM (Kover 80% no `core`); rede, TLS e mDNS ficam em `data`/módulos de plataforma |
| C-5 | Emulador Android fica atrás de NAT: teste real com o tablet é passo humano final |

**RAID.**

| Tipo | Item | Resposta |
|---|---|---|
| Risco | Substituir um banco inteiro perde dados do lado descartado | cópia de segurança local antes de aplicar (A2) e confirmação na tela |
| Risco | Relógios diferentes entre aparelhos | vetor de versões em vez de data para decidir quem é mais novo |
| Risco | Dois aparelhos gravando durante a troca | travar o workspace (trava do ADR-2) e rejeitar troca com escritor ativo |
| Risco | Certificado auto-assinado com TLS no Android | fixar a impressão digital no cliente; não usar a cadeia do sistema |
| Dependência | Ktor, BouncyCastle, JmDNS, gerador de QR | licenças compatíveis com AGPL, a conferir no design |
| Premissa | Um dispositivo em uso por vez | confirmada no roadmap |

## 1.4 Scope Definition

**Dentro.**

| ID | Item |
|---|---|
| S-1 | Especificação neutra do protocolo e do formato do snapshot, com vetores de teste em `fixtures/` |
| S-2 | Vetor de versões por workspace e decisão de troca (adiantado, atrasado, igual, conflito) |
| S-3 | Snapshot consistente por workspace (backup do SQLite) e troca de arquivos ausentes por hash |
| S-4 | Pareamento por QR e texto digitável; certificado por dispositivo; TLS com impressão digital fixada |
| S-5 | Servidor e cliente de sincronização atrás de uma interface de transporte; porta só aberta com a sincronização ativa |
| S-6 | Descoberta por mDNS (JmDNS e NsdManager atrás de interface comum) e IP manual |
| S-7 | Tela Dispositivos (nas configurações): parear, listar, ligar por workspace, sincronizar agora; aviso na Hoje quando uma troca automática ocorre |
| S-8 | Tela de conflito com escolha por workspace e cópia de segurança local da versão descartada |
| S-9 | Exclusão do que nunca sincroniza: chave do provedor, consentimento, configurações do dispositivo |
| S-10 | Emenda da M-9 na memória do projeto e nos documentos |
| S-11 | Prova com dois processos desktop; `reopen.ts` abre o banco recebido no Electron |

**Fora.** Internet e nuvem; fusão por linha; iOS e web; exibição de imagens (R6); teste no tablet real (passo humano final); sincronização do Electron.

**Fronteira do MVP.** S-1 a S-11 provados com dois processos no PC e, no Android, compilação e testes de unidade; a conversa real com o tablet fica como pendência humana. [src: Q1 a Q3 de 1.4]

**Backlog derivado.** Fusão por linha dos conflitos; sincronização do Electron; transporte alternativo (por exemplo Bluetooth ou arquivo).

## 2.3 Requirements Analysis

### Requisitos funcionais

| ID | Requisito | Origem |
|---|---|---|
| FR-1 | A especificação do protocolo e do snapshot existe em documento neutro com vetores de teste; qualquer implementação que cumpra os vetores interopera | S-1 |
| FR-2 | Cada workspace tem um vetor de versões (contador por dispositivo); a comparação de dois vetores dá exatamente um de: igual, local mais novo, remoto mais novo, conflito | S-2 |
| FR-3 | Toda mudança gravada no workspace pelo app avança o contador do dispositivo no vetor | S-2 |
| FR-4 | O snapshot de um workspace é uma cópia consistente do banco, obtida sem parar o app e sem estados parciais de gravação | S-3 |
| FR-5 | Arquivos de imagem ausentes num lado são pedidos ao outro por hash e verificados contra o hash antes de gravar | S-3 |
| FR-6 | O estudante liga a sincronização por dispositivo e por workspace; o padrão é desligado | S-7, A1 |
| FR-7 | Com a sincronização desligada o app não abre porta nem anuncia o aparelho na rede | S-5, S-10 |
| FR-8 | O pareamento usa um código curto de 12 letras e números, que se digita no aparelho novo junto com o endereço (ou escolhendo o aparelho entre os encontrados na rede), e o mesmo contato em QR code; o segredo nunca atravessa a rede: cada lado só envia uma prova que o amarra aos dois certificados | S-4, revisado em 2026-11-29 a pedido do autor |
| FR-9 | Cada aparelho tem um certificado próprio; toda conexão confere a impressão digital pareada e recusa qualquer outra | S-4 |
| FR-10 | Um aparelho não pareado, ou esquecido, não recebe nem envia dados | S-4 |
| FR-11 | O app encontra aparelhos pareados por mDNS e aceita adicionar um endereço IP manualmente | S-6 |
| FR-12 | Com um lado mais novo, o app aplica o snapshot no lado mais antigo, depois de guardar uma cópia de segurança local do banco substituído | S-3, A2 |
| FR-13 | Em conflito o app não aplica nada; mostra a tela de escolha por workspace e só aplica depois da escolha; a versão não escolhida fica como cópia de segurança local | S-8, A2 |
| FR-14 | A sincronização dispara sozinha com aviso quando há aparelho pareado online e workspace ligado, e também por botão “Sincronizar agora” | S-7 |
| FR-15 | Chave do provedor, consentimento, configurações do dispositivo, custos e preços nunca entram no snapshot nem nas mensagens | S-9 |
| FR-16 | O registro de workspaces sincroniza só os nomes; criar, renomear ou apagar workspace em um aparelho não apaga pastas no outro sem confirmação | S-7 |
| FR-17 | Aplicar um snapshot exige pasta marcada pelo app e sem escritor ativo; senão a troca é recusada com mensagem | C-3 |
| FR-18 | O esquema do snapshot recebido é checado: mais novo que o do app é recusado com mensagem; mais antigo é migrado antes de aplicar | S-3 |
| FR-19 | O aviso na Hoje mostra a última troca e conflitos pendentes | S-7 |
| FR-20 | O texto da emenda da M-9 está na memória do projeto e na documentação | S-10 |

### Requisitos não funcionais

| ID | Requisito | Medida |
|---|---|---|
| NFR-1 | Desempenho: trocar um workspace sem mudanças leva menos de 1 s; trocar um banco de 50 MB na rede local leva menos de 20 s | teste de integração com cronômetro (limites assumidos, A3) |
| NFR-2 | Segurança do canal: TLS 1.3 com certificado fixado; falha de impressão digital encerra a conexão antes de qualquer dado | testes de rejeição |
| NFR-3 | O segredo de pareamento vale uma vez e expira em 2 minutos; tentativas erradas limitadas | teste |
| NFR-4 | Integridade: o banco aplicado passa na checagem de integridade do SQLite e abre no núcleo do Electron | `reopen.ts` |
| NFR-5 | Atomicidade: uma troca interrompida (queda de rede, app fechado) deixa o workspace como estava ou totalmente aplicado | teste com falha injetada |
| NFR-6 | Privacidade: logs de rede não contêm segredos, impressões digitais completas nem conteúdo dos dados | revisão e teste de log |
| NFR-7 | Portabilidade: os mesmos módulos de protocolo e versões rodam em desktop e Android; só rede e mDNS são específicos | `core` sem JVM, Kover 80% |
| NFR-8 | Acessibilidade e toque: alvos de 48 dp, ação por botão, dica de teclado só no desktop | revisão das telas [mem: M-22] |
| NFR-9 | Interoperabilidade: os vetores de teste são um JSON estático, independente do código, e as implementações passam neles | teste Kotlin lendo `fixtures/sync/vectors.json` |

### Suposições novas

- A3: os limites de NFR-1 (1 s sem mudança, 20 s para 50 MB) são metas razoáveis para LAN; ajustar depois da primeira medição.
- A4: o segredo de pareamento expira em 2 minutos e aceita 5 tentativas.
- A5: um workspace novo criado em um aparelho só aparece no outro ao ligar a sincronização para ele (FR-16).

## 2.4 User Stories

| ID | História | Critérios de aceite | FR |
|---|---|---|---|
| US-1 | Como estudante, quero parear meu tablet com o PC lendo um QR (ou colando um código), para que só os meus aparelhos conversem | O QR e o texto levam o mesmo conteúdo; código usado ou vencido é recusado; as duas telas mostram a mesma impressão digital | FR-8, FR-9, FR-10 |
| US-2 | Como estudante, quero ligar ou desligar a sincronização e escolher quais workspaces entram, para controlar o que sai do aparelho | Desligada: nenhuma porta aberta, nenhum anúncio; ligada por workspace: só esses trocam | FR-6, FR-7, FR-16 |
| US-3 | Como estudante, quero que meu progresso passe para o outro aparelho sozinho, com aviso, ou ao apertar Sincronizar agora | Lado mais novo substitui o mais antigo; igual não troca nada; aviso na Hoje com a hora | FR-12, FR-14, FR-19 |
| US-4 | Como estudante, quero escolher qual versão manter quando os dois lados mudaram, para não perder estudo por engano | Nada é aplicado antes da escolha; a versão descartada fica como cópia de segurança; “Decidir depois” não troca nada | FR-2, FR-13 |
| US-5 | Como estudante, quero que o app ache meus aparelhos na rede ou aceite o endereço digitado, para sincronizar mesmo sem descoberta automática | mDNS lista aparelhos pareados; IP manual conecta e confere a impressão digital | FR-11 |
| US-6 | Como estudante, quero ter certeza de que chave do provedor, consentimento e configurações não saem do aparelho | Snapshot e mensagens não contêm esses dados | FR-15 |
| US-7 | Como estudante, quero que uma troca interrompida não estrague meus dados e que o banco recebido abra também no MIND em Electron | Queda no meio mantém o estado anterior; banco recebido passa na integridade e abre no Electron; esquema mais novo é recusado | FR-4, FR-5, FR-17, FR-18 |
| US-8 | Como mantenedor, quero o protocolo e o snapshot especificados de forma neutra com vetores de teste, para trocar o transporte ou criar outro cliente sem adivinhar | Documento e vetores existem; Kotlin; contador do vetor avança em toda gravação | FR-1, FR-3, FR-20 |
