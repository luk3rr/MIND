# Requisitos — kmp-foundation

## Original request

Pedido do autor, reescrito pela intenção (regra M-19: os artefatos do AI-DLC não guardam as mensagens literais).

O autor quer usar o MIND também no tablet Android, estudando em alguns momentos no tablet e em outros no PC. A conversa foi assim:

- Perguntou como usar o app no tablet e pediu o esforço e as opções de arquitetura de uma versão Android.
- Definiu os requisitos de sincronização: dados em dia entre os dispositivos, estudo offline em ao menos um deles, e, em caso de conflito, o usuário escolhe qual versão de qual dispositivo manter, presumindo um dispositivo em uso por vez.
- Propôs que o próprio app sincronize quando os dispositivos estiverem na mesma rede, com pareamento por QR ou chave.
- Disse que o MIND vai virar uma central de estudos (assistente, leitores de PDF e de livros), multiplataforma e preparada para evolução, e perguntou se faria sentido escrever o núcleo em Kotlin multiplataforma.

Decisões do autor:

- Plataformas dos próximos 1 a 2 anos: Linux, Windows e Android.
- Anotar com caneta e ter um leitor de PDF e de livros nativo no tablet é essencial.
- Aceita reescrever o núcleo e a interface em outra tecnologia.
- Quer dividir o trabalho em intents, com uma visão geral (o roadmap) para o objetivo final não se perder.
- A escolha da tecnologia já está tomada (GO), então a intent começa pela fundação (R2), sem o spike de viabilidade.

Origem no roadmap: **R2 (`kmp-foundation`, BL-16)** de `.aidlc/roadmap.md`. A R1 (spike) foi descartada pelo autor; os riscos dela entram aqui como walking skeleton.

Contexto consolidado na discussão (compilado pela IA, não é fala do autor; as decisões estão na tabela "Decisões já tomadas" do roadmap):

- Núcleo em Kotlin Multiplatform rodando na JVM em Linux, Windows e Android, com Compose Multiplatform. Sem iOS e sem web por ora.
- O MIND em Electron continua vivo durante a migração; o app novo precisa abrir os `workspace.db` atuais.
- Riscos a validar cedo: LaTeX e Markdown no Compose (desktop e Android), PDF mais tinta com a caneta no tablet, abrir um `workspace.db` real com SQLDelight e rodar uma revisão FSRS (sem implementação oficial em Kotlin: portar `ts-fsrs` ou JNI para `fsrs-rs`).
- Sincronização por LAN (R3) e o resto da migração (R4 a R8) ficam em intents próprias; a fundação precisa deixar a costura pronta (contrato do núcleo e schema).

## 1.1 Intent & stakeholders

**Intenção, em termos de produto.** O MIND hoje é um app desktop em Electron, com núcleo em TypeScript, e não roda no tablet. O autor quer que ele vire uma central de estudos multiplataforma (Linux, Windows e tablet Android), com estudo offline e sincronização entre dispositivos, leitor de PDF e livros com caneta e, mais adiante, assistente. A decisão de migrar para Kotlin Multiplatform já foi tomada. Esta intent (R2 do roadmap) entrega a **fundação**: a base de código nova e a prova, ponta a ponta, de que os riscos que poderiam inviabilizar a escolha não existem. [src: Original request; roadmap R2]

**Problema que pesa mais.** Reescrever ~33 mil linhas sem ter provado cedo que (a) a interface em Compose renderiza o que o MIND precisa (LaTeX e Markdown), (b) o tablet faz PDF com caneta com qualidade, e (c) o app novo lê os dados atuais e agenda revisões do mesmo jeito. Sem isso, o custo de descobrir tarde é a reescrita inteira. [src: discussão de 2026-11-27; roadmap § Riscos]

**Usuário.** O estudante, único usuário do app (desktop e tablet). [src: 261119-generation-relevance § 1.1]

**Medidas de sucesso.** [src: Q1 de 1.1]

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | O app novo compila e abre em Linux, Windows e Android (tablet) | build e execução nos três alvos |
| SM-2 | Abre uma cópia de um `workspace.db` real do MIND atual e lista os itens, sem alterar o original | teste com banco de fixture e execução manual com uma cópia de dados reais |
| SM-3 | Mostra um card com LaTeX e Markdown no desktop e no Android | captura de tela e teste de renderização |
| SM-4 | Faz uma revisão FSRS e o agendamento bate com o do núcleo atual (`ts-fsrs`) para um conjunto de casos | teste de paridade com vetores gerados pelo núcleo atual |
| SM-5 | Abre um PDF no tablet e registra traços da caneta com latência aceitável | execução no tablet; limiar numérico definido em 1.3 |
| SM-6 | O contrato do núcleo e o schema do banco ficam definidos de forma que as intents R3 a R6 não precisem refazê-los | revisão no gate 2.8 |

**Restrições de partida.** Sem prazo fixo. Licença AGPL-3.0, então toda dependência nova precisa ser compatível [mem: M-6]. Código, comentários e commits em inglês, textos ao usuário em pt-BR, cabeçalho nos arquivos de código [mem: M-8]. Dados do usuário fora da instalação [mem: M-10]. Arquivos públicos, sem nome do autor nem finalidade pessoal [mem: M-3]. [src: Q2 de 1.1]

**Partes interessadas.**

| Papel | Quem | O que quer |
|---|---|---|
| Decide | o autor do app (também estudante) | base multiplataforma sólida, sem perder os dados nem os recursos atuais |
| Afetado | o mesmo, no dia a dia | continuar estudando no Electron enquanto o app novo cresce |
| Consultado | nenhum | |

### Assumptions & open questions

- A2: ficam fora desta intent a sincronização por LAN (R3), a ingestão e geração (R6), o leitor completo e as anotações (R5) e a migração dos usuários do Electron (R8). Aqui só entra a costura e a prova dos riscos. A pergunta sobre o que fica fora não foi respondida; o roadmap indica isso — confirmed: no (confirmar no gate 1.1)
- Aberta: qual limiar de latência da caneta é aceitável (SM-5)? Definir em 1.3.

## 1.3 Feasibility, constraints & RAID

### Avaliação de viabilidade

Os três riscos da R1 descartada entram aqui como **hipóteses a provar no walking skeleton**. A tabela diz o que já se sabe e o que falta provar.

| Tema | O que se sabe | O que falta provar | Fonte |
|---|---|---|---|
| Toolchain Kotlin e JDK | O JDK 25 já está na máquina. O Kotlin 2.3.0 (dez/2025) passou a gerar bytecode Java 25 e o 2.4.0 saiu em jun/2026. O Gradle 9.1+ roda em Java 25; o Gradle instalado é o 8.14, então o projeto fixa o próprio Gradle pelo wrapper | Escolher a combinação Kotlin, Gradle e JDK (alvo de bytecode e JDK de execução) e fixá-la | [Kotlin 2.3.0](https://blog.jetbrains.com/kotlin/2025/12/kotlin-2-3-0-released/), [Kotlin 2.4.0](https://blog.jetbrains.com/kotlin/2026/06/kotlin-2-4-0-released/), [Java 25 no Kotlin](https://discuss.kotlinlang.org/t/java-25-compatibility/30760) |
| Interface | O Compose Multiplatform está na série 1.12 (ago/2026) e acompanha o Jetpack Compose | LaTeX e Markdown no desktop e no Android (SM-3); a biblioteca de fórmulas é escolha de 2.6 | [Compose Multiplatform 1.12.0](https://blog.jetbrains.com/kotlin/2026/08/compose-multiplatform-1-12-0/) |
| Banco | O SQLDelight tem o histórico multiplataforma mais longo; o Room KMP existe e roda no desktop JVM | Abrir um `workspace.db` real sem alterar o schema (SM-2) e decidir SQLDelight ou Room em ADR | [Room KMP](https://developer.android.com/kotlin/multiplatform/room?hl=en), [comparação](https://docs.bswen.com/blog/2026-03-14-room-vs-sqldelight-kmp) |
| Caneta | A Ink API do Jetpack está estável na 1.0.0 (versão 1.1.0 em alfa) e foi feita para baixa latência | Latência no PDF do tablet real (SM-5) | [androidx.ink](https://developer.android.com/jetpack/androidx/releases/ink) |
| FSRS | O núcleo atual usa `ts-fsrs`; não há implementação oficial em Kotlin [inferred] | Paridade de agendamento com vetores do núcleo atual (SM-4); escolher entre portar o `ts-fsrs` e usar a `fsrs-rs` por JNI | [src: package.json] |
| Dados atuais | O schema atual é SQLite com migrações Drizzle (0000 a 0008) e arquivos por hash | Abrir sem alterar, e decidir o convívio com o Electron (um escritor por vez) | [src: .aidlc/codekb/MIND/data-model.md] |

### Registro de restrições

| ID | Restrição | Origem |
|---|---|---|
| K-1 | Alvos: Linux, Windows e Android (tablet). Sem iOS e sem web | roadmap |
| K-2 | Kotlin Multiplatform na JVM nos três alvos, interface em Compose Multiplatform | roadmap |
| K-3 | Licença AGPL-3.0; dependências novas precisam ser compatíveis | [mem: M-6] |
| K-4 | Código, comentários e commits em inglês; textos ao usuário em pt-BR; cabeçalho nos arquivos de código; Conventional Commits | [mem: M-8] |
| K-5 | Dados do usuário ficam fora da instalação | [mem: M-10] |
| K-6 | O app novo abre os `workspace.db` do MIND atual e nunca altera o original sem confirmação | decisão do autor |
| K-7 | O Electron continua vivo e mantido durante a migração | decisão do autor |
| K-8 | Arquivos de `.aidlc/` e o repositório são públicos: sem nome do autor nem finalidade pessoal | [mem: M-3] |
| K-9 | Sem prazo fixo | [src: Q2 de 1.1] |
| K-10 | O tablet real não está disponível no início: começa-se no emulador e a caneta (SM-5) é validada depois, no tablet | [src: Q1 de 1.3] |

### RAID

| Tipo | ID | Item | Mitigação ou dono |
|---|---|---|---|
| Risco | R-1 | LaTeX e Markdown no Compose ficam abaixo da qualidade do KaTeX atual | Provar no skeleton (SM-3); alternativas: biblioteca de fórmulas ou WebView embutido |
| Risco | R-2 | Latência da caneta em PDF ruim | Provar no tablet (SM-5); depende da D-1 |
| Risco | R-3 | `workspace.db` real exige recursos do SQLite que a biblioteca escolhida não cobre (FTS5, WAL) | Provar com um banco real (SM-2) |
| Risco | R-4 | Divergência do FSRS entre `ts-fsrs` e a implementação Kotlin | Teste de paridade com vetores (SM-4) |
| Risco | R-5 | Combinação Kotlin, Gradle, AGP e JDK 25 instável | Fixar versões no wrapper; usar uma JDK LTS de execução se necessário (decidir em 2.2) |
| Risco | R-6 | Reescrita de ~33 mil linhas passa do tempo disponível | Entregar em marcos (M1 e M2) e revisar o roadmap a cada intent |
| Assunção | A-1 | Se um risco reprovar, esta intent para e o roadmap é revisto | confirmar no gate 1.3 |
| Assunção | A-3 | A caneta só se fecha com o tablet real; a intent pode terminar com essa verificação como pendência humana | confirmada no gate 1.3 |
| Problema | I-1 | Android SDK e `adb` não estão instalados nesta máquina | instalar na Construction (3.4) |
| Dependência | D-1 | Disponibilidade do tablet para validar a caneta | autor |
| Dependência | D-2 | Instalar o Android SDK de linha de comando e um emulador (Linux) | Construction |

### Recomendação

**GO.** Não há bloqueio técnico conhecido: as bibliotecas necessárias estão estáveis ou maduras, o JDK já existe e o autor já decidiu seguir. O que decide o resultado são as provas do walking skeleton (SM-2 a SM-5). O ponto mais frágil é a **caneta, que depende do tablet (D-1)**; por isso ela fica no último Unit do skeleton.

### Assumptions & open questions

- A-1 (1.3): se um risco reprovar, a intent para e o roadmap é revisto — confirmed: yes (gate 1.3)
- A-3 (1.3): SM-5 só fecha com o tablet real; a intent pode terminar com essa verificação como pendência humana — confirmed: yes (gate 1.3)
- Critério de aprovação da caneta (SM-5): sem diferença perceptível de um app de anotação nativo do tablet, em comparação lado a lado. [src: Q2 de 1.3]
- Aberta: versões exatas de Kotlin, Gradle, Compose Multiplatform, AGP e JDK de execução; decidir em 2.2 e fixar no wrapper.

## 1.4 Scope

### Dentro do escopo

| ID | Entrega | Prioridade | Observação |
|---|---|---|---|
| S-1 | Projeto Gradle multiplataforma em uma pasta nova (`kmp/`) no mesmo repositório, com alvos desktop (Linux e Windows) e Android | Must | [src: Q2 de 1.4] |
| S-2 | Walking skeleton que prova os riscos, nesta ordem: (a) abrir um `workspace.db` real e listar itens (SM-2); (b) card com LaTeX e Markdown (SM-3); (c) revisão FSRS com paridade (SM-4); (d) PDF com caneta no tablet (SM-5) | Must | O (d) é o último e fecha com o tablet real (A-3) |
| S-3 | Contrato do núcleo: esquemas exportáveis equivalentes aos de hoje (zod) e uma interface de banco que isola o SQLite, para a R3 a R6 não refazerem | Must | SM-6 |
| S-4 | Schema e migrações compatíveis com o `workspace.db` atual (0000 a 0008); o app novo reconhece a versão e recusa uma desconhecida | Must | K-6 |
| S-5 | CI com build e testes nos três alvos, sem gerar instaladores | Should | [src: Q1 de 1.4] |
| S-6 | ADR do convívio com o Electron: como o app novo abre os dados atuais sem dois escritores ao mesmo tempo | Must | K-6, K-7 |
| S-7 | Matriz de paridade inicial: áreas do codekb atual contra o app novo (só a lista, sem implementar) | Should | Alimenta a R8 |
| S-8 | Práticas do app novo (Kotlin, Gradle, testes, formatação) e emenda das memórias M-4 e M-5 para o Electron | Must | Estágio 2.2; memória aprovada no gate |

### Fora do escopo

Sincronização por LAN (R3, BL-17) · interface final de estudo (R4, BL-18) · leitor completo e anotações (R5, BL-19) · ingestão e geração (R6, BL-20) · assistente (R7, BL-21) · migração dos usuários e fim do Electron (R8, BL-22) · instaladores `.deb`, Windows e APK pela CI · iOS e web. As intents futuras estão em `.aidlc/roadmap.md` e `.aidlc/backlog.md`.

### Fronteira do MVP

O MVP desta intent é S-1 a S-4 e S-6: um esqueleto que roda nos três alvos e fecha SM-1 a SM-6. S-5, S-7 e S-8 completam a fundação. Se S-2 reprovar em qualquer item, a intent para e o roadmap é revisto (A-1).

```mermaid
flowchart LR
  S1["S-1 projeto Gradle"] --> S2a["S-2a workspace.db real"]
  S1 --> S2b["S-2b LaTeX e Markdown"]
  S2a --> S2c["S-2c FSRS com paridade"]
  S2a --> S3["S-3 contrato e interface de banco"]
  S2a --> S6["S-6 ADR convívio com Electron"]
  S2b --> S2d["S-2d PDF com caneta no tablet"]
  S1 --> S5["S-5 CI três alvos"]
  S3 --> S4["S-4 schema e migrações"]
```

Setas indicam dependência provável entre as entregas; a ordem final dos Units sai em 2.7.

### Proposta de memória (aprovação neste gate; nada é gravado antes)

- **C1, emenda da M-9.** Texto proposto: "M-9: O MIND em Electron nunca abre porta de rede e o renderer só fala com o núcleo por IPC tipado (um canal, esquemas zod). O app multiplataforma (Kotlin) só abre porta de rede enquanto a sincronização estiver ativada pelo usuário, apenas na rede local, com dispositivos pareados por QR e canal TLS com certificado fixado; a chave do provedor de IA, o consentimento e as configurações do dispositivo nunca são sincronizados." A implementação é da R3; a regra fica registrada agora para orientar o contrato (S-3).
- **C2, M-4 e M-5.** Passam a valer só para o app em Electron; as regras do app novo são definidas e aprovadas em 2.2 (S-8).

### Assumptions & open questions

- A-4 (1.4): a pasta do app novo é `kmp/` no mesmo repositório, com a CI em jobs separados dos do Electron — confirmed: yes (resposta Q2 de 1.4; estrutura exata em 2.6)
- A-5 (1.4): instaladores (.deb, Windows, APK) ficam para a R8, ou antes se a R3/R4 precisarem; esta intent só compila e testa — confirmed: yes (gate 1.4)
- Aberta: como o app novo reconhece versões de migração futuras do Electron (decidir em 2.6, S-4).

## 2.3 Requirements

### Functional

| ID | Requirement | Rationale | Acceptance criteria | Priority | Source |
|---|---|---|---|---|---|
| FR-1 | O sistema deve ter um projeto multiplataforma em `kmp/` que gera o app desktop (Linux e Windows) e o app Android | Base única para as intents R3 a R8 | Given um checkout limpo, When se roda o build documentado, Then o desktop abre em Linux e em Windows e o APK de debug instala e abre no emulador Android | Must | [src: S-1, SM-1] |
| FR-2 | O sistema deve abrir um `workspace.db` do MIND atual e listar seus itens (cards e questões) | Compatibilidade com os dados existentes | Given um `workspace.db` de teste com migrações 0000 a 0008, When o app o abre, Then lista os itens com tipo, frente e verso e o status; Given um banco com versão de migração desconhecida, When o app tenta abrir, Then recusa com mensagem clara e não altera o arquivo | Must | [src: S-2a, S-4, SM-2] |
| FR-3 | O sistema não deve alterar o `workspace.db` original sem confirmação explícita | Dados do usuário são o ativo mais valioso; o Electron continua em uso | Given um banco original, When o app o abre e lista, Then o hash do arquivo (incluindo `-wal` e `-shm`) é idêntico antes e depois | Must | [src: K-6, M-10] |
| FR-4 | O sistema deve mostrar um card com Markdown e LaTeX no desktop e no Android | Cards de estudo têm fórmulas hoje (KaTeX) | Given um conjunto de cards de referência (texto, listas, código, fórmulas em linha e em bloco), When o card é aberto, Then todos renderizam sem erro e as fórmulas aparecem legíveis; revisão visual do autor no desktop e no Android | Must | [src: S-2b, SM-3] |
| FR-5 | O sistema deve agendar uma revisão FSRS com resultado idêntico ao do núcleo atual, com fuzz desligado | Revisões não podem mudar de comportamento ao migrar | Given vetores congelados gerados pelo `ts-fsrs` (estados iniciais, as 4 notas, parâmetros padrão e retenção alterada, `enable_fuzz = false`), When o Kotlin calcula o próximo estado, Then `due`, `stability`, `difficulty`, `state`, `reps` e `lapses` batem exatamente | Must | [src: S-2c, SM-4; Q4 de 2.3] |
| FR-6 | O sistema deve abrir um PDF no app Android e permitir desenhar com a caneta sobre a página, apagar e desfazer, mantendo os traços só em memória | Prova que o leitor com caneta é viável | Given um PDF de teste no tablet, When o autor desenha com a S Pen, Then os traços aparecem sobre a página sem diferença perceptível de latência em relação a um app de anotação nativo, em comparação lado a lado; desfazer remove o último traço | Must | [src: S-2d, SM-5; Q2 de 2.3] |
| FR-7 | O sistema deve definir o contrato do núcleo para o subconjunto de canais do skeleton (workspace, itens, estudo, revisão), com regras de versionamento e de erro, e um catálogo de todos os canais atuais mapeados para as intents R3 a R6 | As próximas intents não podem refazer o contrato | Given os esquemas Kotlin do subconjunto e as fixtures JSON geradas pelo núcleo atual, When os testes rodam, Then toda fixture válida é aceita e toda fixture inválida é rejeitada com o mesmo código de erro; o catálogo cobre todos os canais de `channel-names.ts` | Must | [src: S-3, SM-6; Q1 de 2.3] |
| FR-8 | O sistema deve isolar o SQLite atrás de uma interface de banco, de modo que o código de domínio não chame o driver diretamente | Permite trocar o driver por plataforma e preparar a sincronização | Given o código de domínio do skeleton, When se analisa suas dependências, Then ele depende só da interface; os drivers desktop e Android a implementam | Must | [src: S-3] |
| FR-9 | O sistema deve registrar em ADR e implementar a regra de convívio com o Electron (como o app novo abre os dados atuais sem dois escritores ao mesmo tempo) | Os dois apps coexistem até a R8 | Given o Electron aberto sobre um workspace, When o app novo é aberto sobre o mesmo, Then o comportamento decidido no ADR é aplicado (por exemplo, aviso e abertura só leitura) e há teste desse caso | Must | [src: S-6, K-7] |
| FR-10 | O sistema deve ter CI que compila e testa o `kmp/` nos três alvos, sem gerar instaladores | Evita que a base quebre | Given um push, When a CI roda, Then jobs de Linux, Windows e Android executam lint, testes e build de debug e falham se algum passo falhar | Should | [src: S-5, A-5] |
| FR-11 | O sistema deve manter uma matriz de paridade das 16 áreas do app atual contra o app novo | A R8 precisa saber o que falta | Given o codekb, When se lê a matriz, Then cada área tem a intent R-n de destino e uma situação | Should | [src: S-7] |
| FR-12 | O sistema deve ter um gerador das fixtures congeladas no núcleo TypeScript e documentar como regenerá-las | Paridade verificável (FR-5 e FR-7) | Given o núcleo TypeScript, When se roda o gerador, Then as fixtures são produzidas de forma determinística e o Kotlin as consome; não se editam à mão | Must | [src: Q3 de 2.2; M-11] |
| FR-13 | O sistema deve configurar Spotless (ktlint), detekt, Kover e a verificação de cabeçalhos para `kmp/` | Mantém as práticas de 2.2 | Given um arquivo Kotlin sem cabeçalho ou mal formatado, When roda o check, Then falha e aponta o arquivo | Must | [src: S-8; design.md § 2.2] |

### Non-functional

| ID | Category | Measurable target | Verification | Source |
|---|---|---|---|---|
| NFR-1 | Desempenho | Abrir e listar um `workspace.db` de 10 mil itens em até 2 s no desktop e no tablet | teste de medição com banco gerado para o teste (sem dados reais, M-2); no tablet, medição manual registrada | [src: Q3 de 2.3] |
| NFR-2 | Integridade dos dados | Zero bytes alterados no banco original ao abrir e listar | hash antes e depois, incluindo `-wal` e `-shm` | [src: FR-3] |
| NFR-3 | Qualidade | Cobertura mínima de 80% de linhas no código comum e na lógica, medida com Kover | a CI falha abaixo do mínimo | [src: Q2 de 2.2] |
| NFR-4 | Licença | Todas as dependências do `kmp/` são compatíveis com AGPL-3.0 | lista de dependências e licenças revisada no ADR; falha se alguma for incompatível | [mem: M-6] |
| NFR-5 | Reprodutibilidade | Um checkout limpo compila com Gradle wrapper e versões fixas no catálogo, sem passos manuais além dos documentados | build limpo em CI | [src: Q1 e Q4 de 2.2] |
| NFR-6 | Segurança e privacidade | Nenhuma porta de rede aberta e nenhuma chamada a serviço externo nesta intent; sem dados pessoais em fixtures e testes | revisão do código e dos arquivos de teste | [mem: M-2, M-3, M-9] |
| NFR-7 | Portabilidade | O código comum evita APIs só de JVM quando houver alternativa multiplataforma; as exceções ficam em adaptadores e listadas no ADR | revisão das dependências em 2.6 | [src: roadmap, iOS fora por ora] |
| NFR-8 | Usabilidade da caneta | Sem diferença perceptível de latência frente a um app de anotação nativo do tablet | comparação lado a lado, registrada pelo autor | [src: Q2 de 1.3] |
| NFR-9 | Manutenibilidade | Spotless e detekt sem violações; cabeçalho em todo arquivo novo | check no pre-commit e na CI | [mem: M-8] |

### Constraints · Out of scope · Glossary

**Restrições:** K-1 a K-10 de 1.3. **Fora do escopo:** o definido em 1.4 (sincronização, UI final de estudo, leitor completo, ingestão e geração, assistente, migração de usuários, instaladores, iOS e web).

| Termo | Significado |
|---|---|
| KMP | Kotlin Multiplatform: código comum em Kotlin para vários alvos |
| Skeleton | O primeiro corte ponta a ponta (walking skeleton) que prova os riscos |
| Fixture congelada | Arquivo de referência gerado pelo núcleo TypeScript, não editado à mão (M-11) |
| Paridade | O app novo produz o mesmo resultado que o núcleo atual para as mesmas entradas |
| Workspace | Pasta de dados por assunto, com `workspace.db` e arquivos |
| Convívio | Período em que o Electron e o app novo existem ao mesmo tempo |

### Assumptions & open questions

- A-7 (2.3): o fuzz do FSRS fica fora da paridade exata desta intent; vira requisito da R4 depois de verificar se o fuzz do `ts-fsrs` é determinístico — confirmed: yes (gate 2.3)
- A-8 (2.3): a medição de desempenho do tablet vale como medição manual do autor; no emulador só se registra o resultado como referência — confirmed: yes (gate 2.3)
- Aberta: as fixtures da FR-4 (cards de referência com LaTeX) serão geradas com texto fictício (M-2).

## 2.4 User stories

Duas personas: o **Estudante** (usa o app para estudar, no desktop e no tablet) e o **Desenvolvedor** (o autor trabalhando no código). Todas as histórias desta intent são de fundação; nenhuma pergunta ficou em aberto, então este estágio não precisou de perguntas ao autor.

### US-1 Compilar e abrir o app nos três alvos  (FR-1, FR-13)  Persona: Desenvolvedor

Como desenvolvedor, quero compilar e abrir o app novo no Linux, no Windows e no emulador Android a partir de um checkout limpo, para ter uma base única onde construir as próximas intents.

- AC1: Given um checkout limpo, When rodo o build documentado, Then o app desktop abre em Linux e em Windows e o APK de debug instala e abre no emulador.
- AC2: Given um arquivo Kotlin sem cabeçalho ou mal formatado, When rodo o check, Then ele falha apontando o arquivo.

### US-2 Abrir meus dados atuais sem alterá-los  (FR-2, FR-3)  Persona: Estudante

Como estudante, quero abrir no app novo um workspace que já uso no MIND atual e ver meus cards e questões, sem que nada seja alterado, para confiar na migração.

- AC1: Given um `workspace.db` do MIND atual, When o app novo o abre, Then lista cards e questões com frente, verso e status.
- AC2: Given o mesmo arquivo, When o app termina, Then o hash do banco e dos arquivos `-wal` e `-shm` é idêntico ao de antes.
- AC3: Given um banco com versão de migração que o app não conhece, When tento abrir, Then vejo uma mensagem clara e o arquivo fica intacto.

### US-3 Ver minhas fórmulas e textos formatados  (FR-4)  Persona: Estudante

Como estudante, quero que cards com Markdown e fórmulas apareçam corretamente no desktop e no tablet, para estudar com a mesma qualidade de hoje.

- AC1: Given um conjunto de cards de referência, When os abro no desktop e no Android, Then texto, listas, código e fórmulas em linha e em bloco aparecem sem erro e legíveis.

### US-4 Manter minha agenda de revisões  (FR-5, FR-12)  Persona: Estudante

Como estudante, quero que o app novo calcule as revisões do mesmo jeito que o atual, para que minha agenda de estudo não mude ao migrar.

- AC1: Given vetores congelados gerados pelo núcleo atual (com fuzz desligado), When o Kotlin calcula o próximo estado para as quatro notas, Then `due`, `stability`, `difficulty`, `state`, `reps` e `lapses` batem exatamente.

### US-5 Anotar um PDF com a caneta no tablet  (FR-6)  Persona: Estudante

Como estudante, quero desenhar com a S Pen sobre um PDF no tablet, para anotar como faria no papel.

- AC1: Given um PDF no tablet, When desenho com a caneta, Then os traços aparecem sobre a página sem diferença perceptível de latência em relação a um app de anotação nativo.
- AC2: Given traços desenhados, When uso desfazer ou apagar, Then o último traço some.

### US-6 Ter contrato, interface de banco e fixtures prontos  (FR-7, FR-8, FR-12)  Persona: Desenvolvedor

Como desenvolvedor, quero um contrato do núcleo, uma interface de banco e fixtures de paridade, para que as intents seguintes (sincronização, estudo, leitor, geração) não precisem refazer a fundação.

- AC1: Given as fixtures JSON do contrato, When os testes rodam, Then toda válida é aceita e toda inválida é rejeitada com o mesmo código de erro.
- AC2: Given o código de domínio do skeleton, When analiso suas dependências, Then ele só conhece a interface de banco.
- AC3: Given o catálogo de canais, When o leio, Then cada canal atual aponta a intent R-n que o assume.

### US-7 Usar os dois apps sem corromper os dados  (FR-9)  Persona: Estudante

Como estudante, quero poder abrir o app novo enquanto ainda uso o Electron, sem risco de corromper meus dados, para migrar com calma.

- AC1: Given o Electron aberto sobre um workspace, When abro o app novo sobre o mesmo workspace, Then ele aplica a regra decidida no ADR (por exemplo, avisa e abre só leitura) e nada é gravado.

### US-8 Manter a base saudável por CI  (FR-10)  Persona: Desenvolvedor

Como desenvolvedor, quero que a CI compile e teste o `kmp/` nos três alvos a cada push, para que a base não quebre sem aviso.

- AC1: Given um push, When a CI roda, Then os jobs de Linux, Windows e Android executam lint, testes e build de debug e falham se algum passo falhar.

### US-9 Saber o que falta para aposentar o Electron  (FR-11)  Persona: Desenvolvedor

Como desenvolvedor, quero uma matriz de paridade das áreas do app atual, para que a migração não perca nenhuma funcionalidade.

- AC1: Given o codekb, When leio a matriz, Then cada uma das 16 áreas tem a intent R-n de destino e uma situação.

### Cobertura FR ↔ história

| Requisito | Histórias |
|---|---|
| FR-1 | US-1 |
| FR-2, FR-3 | US-2 |
| FR-4 | US-3 |
| FR-5, FR-12 | US-4, US-6 |
| FR-6 | US-5 |
| FR-7, FR-8 | US-6 |
| FR-9 | US-7 |
| FR-10 | US-8 |
| FR-11 | US-9 |
| FR-13 | US-1 |

Os requisitos não funcionais NFR-1 a NFR-9 são verificados dentro dos Units (2.7) e não têm história própria.

### Assumptions & open questions

- Nenhuma suposição nova; as de 2.3 seguem valendo.
