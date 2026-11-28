# Design — kmp-foundation

## 2.1 Codebase analysis

Resumo do MIND atual (Electron), que é a **especificação viva** do que o app novo precisa reproduzir. Detalhes e proveniência em `.aidlc/codekb/MIND/` (analisado em ca35bd4, v0.10.0, revisado com o autor em 2026-11-27). Este estágio descreve o código **existente**; o desenho do app novo é do 2.6.

```mermaid
flowchart TB
  subgraph Renderer["Renderer: React 19, Vite, KaTeX (19 páginas, 52 componentes)"]
    UI["Páginas e componentes"] --> Hook["useInvoke / window.mind.invoke"]
  end
  Hook -->|"IPC: um canal mind:invoke, esquemas zod"| Router["main/ipc: router e handlers"]
  Router --> Core["core/core.ts"]
  Core --> Dom["Serviços: study, practice, review, stats, time, generation, importing, images, reader, chat"]
  Core --> LLM["llm: OpenRouter, consentimento, custos"]
  Dom --> DB[("SQLite: app.db e workspace.db por workspace")]
  Dom --> FS[("Arquivos: workspaces/uuid/files, imagens por hash")]
  Dom --> Wk["Workers: extração, leitor de PDF, embeddings"]
```

O renderer só enxerga o núcleo pelo contrato IPC; o núcleo é testável sem Electron (diálogos entram por `UiBridge`). [src: codekb architecture.md; src/main/ipc/handlers.ts:46-55]

### Tamanho e módulos (linhas de código sem testes, em `src/core`)

| Módulo | Linhas | Observação |
|---|---|---|
| `generation` | 3.011 | geração com LLM, juiz de relevância, lotes |
| `contracts` | 1.868 | esquemas zod por canal; base do contrato do app novo |
| `ingestion` | 1.287 | PDF (mupdf), DOCX, texto, web, OCR, chunker |
| `importing` | 1.163 | planilhas CSV e XLSX, zip com imagens |
| `llm` | 1.000 | provedor, consentimento, custos |
| `study` e `practice` | 934 e 839 | FSRS para cards; questões fora do FSRS |
| `retrieval` | 750 | BM25 e embeddings |
| `reader` | 713 | leitor de PDF, posição, busca, recorte |
| `stats` e `time` | 661 e 611 | estatísticas e tempo de estudo |
| `images` | 630 | imagens em cards e questões, varredura |
| demais (`db`, `workspaces`, `analysis`, `review`, `authoring`, `jobs`, `notebook`, `assist`, `update`, `chat`, `settings`, `verification`, `today`) | cerca de 3.700 | |

Núcleo cerca de 17,9 mil linhas, renderer cerca de 14,7 mil, processo principal cerca de 1,3 mil; os testes somam aproximadamente o mesmo tamanho do código. [src: contagem em 2026-11-27]

### O que decide a portabilidade para Kotlin

| Peça atual | Papel | Para o app novo (a decidir em 2.6) |
|---|---|---|
| `better-sqlite3` + Drizzle (acesso síncrono) | banco por workspace, WAL, FTS5 em `chunk` | SQLDelight ou Room KMP; o `workspace.db` precisa abrir sem mudança (SM-2) |
| `ts-fsrs` | agendamento dos cards | portar ou JNI para `fsrs-rs`; paridade por vetores (SM-4) |
| `mupdf` (WASM, AGPL) | texto e páginas de PDF | binding Java do MuPDF ou o renderizador do Android; fora desta intent além do skeleton |
| `tesseract.js`, `onnxruntime-node` | OCR e embeddings | só na R6 |
| `zod` (IPC, LLM, dados) | contrato validado | esquemas Kotlin serializáveis, com vetores de teste compartilhados (SM-6) |
| React, KaTeX, CSS | interface | Compose; LaTeX e Markdown são o risco SM-3 |
| `worker_threads`, `UiBridge`, diálogos Electron | trabalho em segundo plano e arquivos | corrotinas e `expect/actual` por plataforma |

### Dados que o app novo precisa abrir

`app.db` (workspaces, configurações, consentimento, custos) e, por workspace, `workspace.db` com `job`, `material`, `chunk` (mais FTS), `topic`, `generation_run`, `item`, `card_state`, `review_log`, `attempt`, `pretest_attempt`, `study_session`, `chat_message`, `chunk_embedding`, `image` e `meta`, em migrações Drizzle 0000 a 0008 (workspace). As chaves são inteiros autoincrementais; só `image` usa hash. Arquivos ficam em `workspaces/<uuid>/files/`, e o backup é um `.zip` com manifesto. [src: codekb data-model.md; src/core/db/workspace-schema.ts]

### Áreas que alimentam a matriz de paridade (S-7)

Workspaces e backup · ingestão (PDF, Word, Markdown, texto, web) e OCR · análise e rótulos de trechos · busca (BM25 e embeddings) · geração e verificação de fonte · revisão e aprovação · estudo (FSRS) · prática de questões, pré-teste e feedback postergado · caderno de erros · estatísticas e calibração · tempo de estudo e metas · leitor de PDF e recorte · criação manual, ajuda do modelo e importação de planilhas · imagens · chat com citações · configurações, consentimento e custos · atualização automática.

### Baseline

Último baseline registrado: 1504 testes passando, 96,23% de linhas (commit fe5170d). Não foi reexecutado nesta intent, porque ela não altera o Electron. Código novo vai em `kmp/`, fora do que o `pnpm` lê. [src: codekb quality-and-risks.md]

### Assumptions & open questions

- O codekb registra o app atual como era em ca35bd4; mudanças no Electron durante a migração (por exemplo, `import-exam-questions`) precisam ser refletidas na matriz de paridade (S-7).
- `app.db` tem migrações próprias (diretório `migrations/app`); como o app novo trata a versão dessas migrações é decisão de 2.6.

## 2.2 Team practices

Práticas do projeto, com evidência no repositório, e o que muda para o app novo (`kmp/`). Só o que o autor afirma vai para a memória do projeto.

### Práticas atuais (Electron)

| Tema | Prática | Evidência |
|---|---|---|
| Atalhos | `make check` (lint, formatação, tipos e testes com cobertura), `make fmt`, `make test`, `make e2e`, `make package` | [src: Makefile] |
| Hook de pre-commit | formatação, lint e cabeçalhos dos arquivos em stage | [src: .githooks/pre-commit; scripts/pre-commit.ts] |
| Cabeçalho | `Filename`, `Created on`, `Author` em todo arquivo de código, verificado por script | [src: scripts/check-headers.mjs] |
| Testes | Vitest com cobertura mínima de 80% de linhas; e2e com Playwright no Electron real; LLM sempre mockado | [src: vitest.config.ts; mem: M-5] |
| CI | job `verify` (lint, formato, tipos, testes, e2e com xvfb) e job `package` (.deb, lintian, instalação, atualização sem perder dados) | [src: .github/workflows/ci.yml] |
| Commits | Conventional Commits, atômicos, direto na `main`, sem `git push` até o fim da Construction | [mem: M-5, M-7, M-8] |
| Idioma | código em inglês; textos ao usuário em pt-BR | [mem: M-8] |
| Licença | AGPL-3.0; dependências compatíveis | [mem: M-6] |

### Práticas propostas para o app novo (`kmp/`)

| Tema | Prática | Origem |
|---|---|---|
| Build | Gradle com wrapper fixo e catálogo de versões (`libs.versions.toml`); toolchain JDK 21 LTS baixado pelo Gradle | [src: Q4 de 2.2] |
| Formatação e lint | Spotless com ktlint e detekt, rodando no pre-commit e na CI | [src: Q1 de 2.2] |
| Testes | `kotlin.test` em `commonTest`, JUnit nos alvos JVM e testes Android no emulador; LLM sempre mockado | [mem: M-5] |
| Cobertura | mínimo de 80% de linhas no código comum e na lógica, medido com Kover (a UI Compose fica de fora) | [src: Q2 de 2.2] |
| Paridade | fixtures congeladas geradas pelo núcleo TypeScript atual (FSRS, contrato, schema), consumidas pelo Kotlin; não se editam à mão | [src: Q3 de 2.2; mem: M-11] |
| Cabeçalho | `Filename`, `Created on`, `Author` em todo arquivo Kotlin novo, em bloco KDoc; o script atual passa a cobrir `kmp/` | [mem: M-8] |
| CI | jobs próprios para `kmp/`, separados dos do Electron: Linux (lint, testes, desktop), Windows (testes e desktop) e Android (testes e `assembleDebug`); sem gerar instaladores | [src: 1.4, S-5, A-5] |
| Commits e idioma | mesmas regras do Electron | [mem: M-7, M-8] |

### Memória proposta (aprovação neste gate; nada é gravado antes)

- **C2, emenda de M-4 e M-5.** "M-4 e M-5 (TypeScript, Electron, Vitest e Playwright) valem para o app em Electron, na raiz do repositório. O app multiplataforma em `kmp/` segue a M-20."
- **C3, nova M-20.** "O app multiplataforma vive em `kmp/` (Kotlin Multiplatform, Compose, Gradle com wrapper e catálogo de versões, JDK 21 por toolchain). Formatação e estilo com Spotless (ktlint) e detekt; testes com `kotlin.test` e cobertura mínima de 80% de linhas no código comum (Kover); paridade com o núcleo TypeScript por fixtures congeladas geradas por ele; cabeçalho `Filename`/`Created on`/`Author` em todo arquivo Kotlin novo; CI em jobs próprios."

### Assumptions & open questions

- A-6 (2.2): o JDK 21 por toolchain é a escolha padrão; o ADR de 2.6 confirma a combinação Kotlin, Gradle, AGP e JDK depois de testar a compilação — confirmed: yes (gate 2.2)
- Aberta: onde ficam as fixtures de paridade (reaproveitar `fixtures/` ou uma pasta nova); decidir em 2.6.

## 2.6 Domain & components

O app novo vive em `kmp/`, no mesmo repositório do Electron (A-4). Esta seção desenha a fundação: módulos, responsabilidades e as decisões (ADR) que as próximas intents herdam.

### Componentes

```mermaid
flowchart TB
  subgraph Apps["Aplicativos (casca fina por plataforma)"]
    D["desktopApp: Linux e Windows"]
    A["androidApp: tablet, PDF e caneta"]
  end
  UI["ui: telas Compose compartilhadas"]
  Core["core: domínio, contrato, portas"]
  Data["data: SQLDelight, drivers JDBC e Android"]
  Fx["fixtures/parity: JSON congelado do núcleo TypeScript"]
  TS["scripts/make-parity-fixtures.ts"]
  D --> UI
  A --> UI
  UI --> Core
  Core -->|"porta WorkspaceStore"| Data
  Data --> DB[("workspace.db atual, migrações 0000 a 0008")]
  TS -->|"gera"| Fx
  Fx -.->|"testes de paridade"| Core
```

Setas cheias são dependências de código; a tracejada é dependência de teste. `core` não conhece SQLite, Compose nem plataforma.

| Componente | Responsabilidade | Interfaces | Dados que possui |
|---|---|---|---|
| `kmp/core` (commonMain) | modelos de item e card, agendamento FSRS (adaptador sobre a biblioteca escolhida), regras de abertura de workspace (versão e trava), contrato (DTOs `@Serializable`, `Result`, erros, versão), portas | `WorkspaceStore` (porta de banco), `Clock`, `CoreApi` (funções `suspend` por caso de uso) | nenhum dado persistente; só regras |
| `kmp/data` | SQL tipado (SQLDelight), aplicação das migrações compartilhadas, drivers (JDBC no desktop, Android no tablet), teste de paridade de schema | implementa `WorkspaceStore` | o arquivo `workspace.db` (formato definido pelo Electron durante o convívio) |
| `kmp/ui` | telas de diagnóstico do skeleton (abrir workspace, listar itens, card com Markdown e LaTeX, revisão FSRS) | usa `CoreApi` | nenhum |
| `kmp/desktopApp` | janela desktop (Linux e Windows), diálogo de arquivo | usa `ui` | preferências do app |
| `kmp/androidApp` | app Android, leitor de PDF com camada de caneta (PdfRenderer e `androidx.ink`) | usa `ui` | nenhum (traços só em memória, FR-6) |
| `fixtures/parity` + gerador | vetores congelados gerados pelo núcleo TypeScript (FSRS, contrato, versões de migração) | arquivos JSON | referência congelada (M-11) |

### Decisões (ADR)

**ADR-1 Banco: SQLDelight, com o SQL das migrações atuais como fonte da verdade.** *Contexto:* o `workspace.db` tem migrações `.sql` (0000 a 0008), controle próprio em `_migrations(id, applied_at)`, WAL, chaves estrangeiras ligadas e FTS5 em `chunk`; o Electron recusa banco com migração que não conhece (`ARCHIVE_INCOMPATIBLE`). [src: src/core/db/migrate.ts; src/core/db/connection.ts] *Decisão:* SQLDelight no `kmp/data`; os arquivos `.sq` são derivados do mesmo SQL, e um teste de paridade aplica as migrações compartilhadas num banco vazio e compara o schema com o dos `.sq`. O app novo aplica as migrações com a mesma tabela `_migrations`, recusa banco com id desconhecido (mesmo código de erro) e **não cria migrações próprias enquanto o Electron existir**: mudança de schema nasce em `src/core/db/migrations` e as duas pontas a recebem. *Alternativas:* Room KMP (gera o schema a partir de entidades Kotlin e inverte a fonte da verdade). *Consequências:* FTS5 e WAL são provados no skeleton (R-3); se falhar, plano B é Room KMP. Atende FR-2, FR-8, NFR-2.

*Resultado do UNIT-3 (2026-11-28).* SQLDelight 2.4.1 funciona com o AGP 9.5.3 e o Kotlin 2.4.21; o SQL das migrações do Electron vira o `GeneratedMigrations` e os `.sq` declaram só as tabelas usadas, com um teste de colunas contra o banco real. **FTS5:** o SQLite do sistema do Android não tem o módulo (`no such module: fts5`, emulador API 35), então a ADR passou a usar o **SQLite empacotado** (`androidx.sqlite` bundled) em todos os alvos, por um driver do SQLDelight em código comum (`BundledSqlDriver`); desktop e Android rodam o mesmo motor, com FTS5 e WAL, e o banco é aberto com `SQLITE_OPEN_READONLY`. Descartados: o driver JDBC do desktop e o driver padrão do SQLDelight no Android (ele grava a versão do schema no arquivo). O Room KMP deixou de ser necessário como plano B. A revisão de portabilidade (NFR-7): o código comum do `data` usa só `androidx.sqlite`, o SQLDelight e uma função `expect` de existência de arquivo; não há dependência só de JVM fora de `desktopMain` e `androidMain`, que só têm a implementação de `fileExists`.

**ADR-2 Convívio com o Electron: dados compartilhados, um escritor por vez, com trava.** *Contexto:* os dois apps coexistem até a R8 e o autor quer estudar em qualquer um. *Decisão:* o app novo e o Electron usam a mesma pasta de dados e o mesmo schema (ADR-1); um escritor por vez, coordenado por um arquivo de trava na pasta de dados (`.mind-writer.lock`, com app, pid e hora). Nesta intent o app novo **só lê**: abre o banco em modo somente leitura e, se a trava existir ou o Electron estiver ativo, mostra um aviso. A escrita (R4) passa a respeitar a trava. O Electron hoje não cria essa trava; a mudança aditiva do lado dele fica como item de backlog (BL-23). *Alternativas:* cópia importada com pasta própria (as cópias divergem e o estudo no app novo não volta ao Electron); somente leitura até a R8 (atrasa o marco M1). *Consequências:* uma única fonte da verdade, sem reconciliação, mas depende do BL-23 para a proteção valer nos dois sentidos. Atende FR-3, FR-9, US-7.

*Resultado do UNIT-7 (2026-11-28).* Implementada a regra de leitura com aviso: `DefaultCoreApi.openWorkspace` lê `<dados>/.mind-writer.lock` (`WriterLock`, JSON com `app`, `pid`, `startedAt` e `version`) e, se for válida e o processo estiver vivo, devolve o sucesso em somente leitura com `warnings = ["WRITER_ACTIVE"]`; trava velha (processo morto), ausente ou inválida é ignorada. A checagem do processo é da plataforma: no desktop `ProcessHandle`, no Android sempre `false` (o Android não enxerga processos de outros apps, e a trava lá é irrelevante). O aviso aparece na interface por `WriterActiveBanner` (a ligação à tela é do UNIT-6). Nada é gravado em nenhum caso: o teste confere o hash de todos os arquivos da pasta de dados. O Electron ainda não cria a trava (BL-23).

**ADR-3 Estrutura do repositório e das fixtures.** `kmp/` com os módulos `core`, `data`, `ui`, `desktopApp` e `androidApp`, um build Gradle com wrapper, catálogo de versões e convenções compartilhadas. As fixtures de paridade ficam em `fixtures/parity/` (a pasta `fixtures/` já guarda referências congeladas, M-11) e são geradas por `scripts/make-parity-fixtures.ts`, executado com o `pnpm` existente; o Kotlin as lê como recurso de teste. A CI do `kmp/` roda em jobs próprios (A-4). Atende FR-1, FR-10, FR-12, NFR-5.

**ADR-4 Interface e LaTeX: Compose Multiplatform, com biblioteca Compose-native primeiro e KaTeX em WebView/JCEF como plano B.** *Contexto:* o risco SM-3. Existem bibliotecas KMP que renderizam Markdown com LaTeX (por exemplo, `zly2006/Markdown` com `zly2006/latex`, `huarangmeng/Markdown`, ou o renderizador de Markdown `mikepenz/multiplatform-markdown-renderer` mais uma biblioteca de LaTeX); a qualidade em desktop e Android precisa ser medida. [src: pesquisa em 2026-11-28] *Decisão:* o skeleton avalia as candidatas contra um conjunto de cards de referência (texto, listas, código, fórmulas em linha e em bloco), com critérios: funciona em desktop e Android, cobre o que o KaTeX atual cobre no conjunto, licença compatível com AGPL e manutenção ativa. A escolhida é registrada como atualização desta ADR ao fim do Unit. Se nenhuma passar, plano B: KaTeX embutido (WebView no Android, JCEF no desktop) só para o conteúdo do card. Atende FR-4, NFR-4, NFR-7.

*Resultado do UNIT-5 (2026-11-28), aprovado pelo autor no gate T-5.8.* A candidata avaliada foi a **`huarangmeng/Markdown` 1.7.3** (`io.github.huarangmeng:markdown-renderer`, MIT, ativa; o README declara Kotlin 2.4.21, Compose Multiplatform 1.12.2 e compileSdk 37, a nossa toolchain). Ela renderizou nos dois alvos (desktop e emulador Android) o conjunto de nove cards de referência: negrito, itálico, tachado, sobrescrito e subscrito, listas com tarefas, código com realce, tabela, fórmulas em linha e em bloco (fração, raiz, somatório, integral, limite, matriz e casos), com as fontes KaTeX empacotadas. Três ajustes foram necessários: `enableScroll = false` (ela traz uma rolagem própria que quebra dentro de uma lista rolável), as cores do tema do Material (`MarkdownDefaults.material3Colors()`; o padrão segue o tema do sistema e saía claro sobre claro) e `LatexTheme.material3()`. Pendências cosméticas: as fórmulas ficam com um retângulo de fundo um pouco mais claro que o card (o `LatexTheme` não é um `data class` e a opção de fundo não foi achada) e não há seleção de texto verificada. As 174 dependências do desktop são Apache-2.0 ou MIT. **Risco a registrar:** a dependência única traz Coil3, Ktor3 e renderizadores de diagramas (Mermaid, PlantUML e DOT), capazes de rede; este app não renderiza imagem por URL nem diagrama, mas a R4 deve bloquear isso nos componentes do Markdown (M-9 e NFR-6). Plano B (KaTeX em WebView ou JCEF) não foi necessário. As outras candidatas (`zly2006` e `mikepenz` com uma biblioteca de LaTeX à parte) não foram testadas, porque a primeira passou nos critérios.

**ADR-5 Versões e toolchain.** Kotlin 2.4.x, Compose Multiplatform 1.12.x, Gradle 9.x pelo wrapper, plugin do Android compatível com o Compose e JDK 21 LTS por toolchain (A-6). As versões exatas são fixadas no catálogo no primeiro Unit, depois de provar que o build limpo funciona nos três alvos, e esta ADR é atualizada com elas. Atende FR-1, NFR-5.

*Versões fixadas no UNIT-1 (2026-11-28, build verificado no Linux e no emulador):*

| Peça | Versão | Observação |
|---|---|---|
| Gradle (wrapper) | 9.6.1 | o AGP 9.5.x exige Gradle 9.6.0 ou superior; o Kotlin 2.4 declara validação até a série 9.5 e o build não mostrou erro |
| Kotlin | 2.4.21 | |
| Compose Multiplatform | 1.12.2 (`material3` 1.9.0) | dependências declaradas por coordenada, sem os atalhos `compose.*` (descontinuados) |
| Android Gradle Plugin | 9.5.3 | módulos KMP usam `com.android.kotlin.multiplatform.library` com o bloco `android {}` |
| `compileSdk` | 37 | as dependências do Compose 1.12 exigem 37; instalada a plataforma `android-37.0` |
| `minSdk` / `targetSdk` | 30 / 35 | |
| JDK | 21 por toolchain (resolver foojay 1.0.0) | o JDK 25 do sistema só roda o Gradle |
| Spotless / ktlint | 8.9.0 / 1.8.0 | |
| detekt | 2.0.0-alpha.6 (`dev.detekt`) | única linha do plugin nova publicada para Kotlin recente; a 1.x não foi tentada; é só ferramenta de build |
| Kover | 0.9.9 | |
| Relatório de licenças | `com.github.jk1.dependency-license-report` 3.1.5 | cobre o `desktopApp`; as 98 dependências são Apache-2.0 |

*Desvio do desenho de 3.x:* a configuração ficou nos scripts de cada módulo e no `build.gradle.kts` da raiz, sem o módulo `build-logic` com plugins de convenção. Há pouca duplicação hoje; os plugins de convenção entram quando os módulos crescerem.

**ADR-6 FSRS: testar a FsrsKt (FSRS-6) e, se a licença ou a paridade falharem, portar o `ts-fsrs`.** *Contexto:* o núcleo atual usa `ts-fsrs` ^6.0.0, com parâmetros do app e fuzz ligado por padrão. Há bibliotecas FSRS em Kotlin Multiplatform (`FsrsKt` para FSRS-6, `fsrs-kotlin` para FSRS-5); a versão do algoritmo do `ts-fsrs` 6 como FSRS-6 é [inferred] e precisa ser confirmada. *Decisão:* o skeleton roda os vetores congelados (fuzz desligado, A-7) na `FsrsKt`; adota-se se a licença for compatível com AGPL e a paridade bater exatamente; senão porta-se o `ts-fsrs` (pequeno e puro). JNI para `fsrs-rs` está descartado: exigiria binários nativos por plataforma. O núcleo conhece só uma interface de agendador, então a troca não vaza. Atende FR-5, NFR-4.

*Resultado do UNIT-4 (2026-11-28).* A **`FsrsKt` não foi adotada**: é GPL-3.0 (combinável com a AGPL-3.0 pelo § 13 da GPLv3) e implementa só a fórmula do FSRS-6 (cinco arquivos, sem etapas de aprendizado nem estados Novo, Aprendendo, Revisão e Reaprendendo), então não reproduz o agendamento do `ts-fsrs` nem o `fsrs_json` do app. **Portou-se o `ts-fsrs` 6.0.0** (MIT, aviso em `kmp/THIRD-PARTY-NOTICES.md`) para `core/.../fsrs/`: o modelo FSRS-6 (21 pesos padrão, confirmado no código; A-10), o agendador básico com etapas de aprendizado e o leitor e escritor do `fsrs_json`. O port reproduz **os 31 vetores exatamente** (JSON do cartão, vencimento, estado, `reps`, `lapses` e as quatro prévias). Pontos que importaram: o `Math.round` do JavaScript arredonda a metade para cima (o do Kotlin é bancário), o dia decorrido é a diferença de dias UTC, números inteiros saem sem fração e as datas saem com milissegundos. O **fuzz** do `ts-fsrs` é determinístico (PRNG `fnv1a` com `mulberry32`, semente `tempo_reps_dificuldade×estabilidade`), então pode ser portado com paridade exata na R4; fica fora desta intent (A-7).

*Atualização do UNIT-6 (2026-11-28).* O **fuzz do `ts-fsrs` foi portado** (`Fuzz.kt`: `fnv1a` e `mulberry32` com a semente `tempo_reps_dificuldade×estabilidade`) para a prévia do card sair igual à do app, que liga o fuzz por padrão. Os vetores ganharam um conjunto com fuzz (50 casos ao todo) e o port reproduz todos, no desktop e no emulador (ART). Risco registrado: a semente usa o texto do número `dificuldade×estabilidade`; o Kotlin imprime o `Double` como o JavaScript nas faixas usadas, mas versões antigas do Android (abaixo da API 33) podem imprimir dígitos diferentes, e por isso há teste no emulador.

**ADR-7 Contrato: DTOs `@Serializable`, mesmos códigos de erro e fixtures geradas dos esquemas zod.** O app novo mantém `Result<T>` (`ok` com `data`, ou `ok: false` com `error{code,message,fields?}`) e `CONTRACT_VERSION` (hoje 2) como no núcleo atual, de modo que a sincronização (R3) e as intents seguintes falem o mesmo vocabulário. O contrato do app novo é uma interface Kotlin (`CoreApi`) em processo, não um canal IPC; o que é compartilhado é o formato dos dados e dos erros. O subconjunto do skeleton (workspace, itens, estudo, revisão) é validado por fixtures válidas e inválidas geradas dos zod; um catálogo (`channel-catalog.md`, gerado por script a partir de `channel-names.ts`) mapeia todos os canais para a intent R-n que os assume. Atende FR-7, FR-12, NFR-6 (sem porta de rede, M-9).

**ADR-8 PDF e caneta no skeleton (só Android): `PdfRenderer` com camada `androidx.ink`.** *Contexto:* a biblioteca Jetpack PDF (com anotação por ink) ainda está em alfa e exige um plugin do Android recente; a Ink API 1.0.0 é estável e foi feita para baixa latência. [src: pesquisa em 2026-11-28] *Decisão:* o skeleton renderiza páginas com `PdfRenderer` (plataforma) e desenha os traços numa camada `androidx.ink` sobre elas, para controlar a latência (SM-5). Persistência de anotações, seleção de texto e suporte a livros são avaliados na R5 (Jetpack PDF e MuPDF). Atende FR-6, NFR-8.

*Resultado do UNIT-8 (2026-11-29):* a tela do leitor (`ReaderActivity`, só no Android) renderiza o PDF fictício `sample-study.pdf` com `PdfRenderer` e desenha por cima com `androidx.ink` 1.0.0 (Apache-2.0), com `InProgressStrokesView`, previsão de movimento (`input-motionprediction`) e `CanvasStrokeRenderer` para os traços prontos. Só a caneta desenha e apaga (toque de dedo ou palma não é consumido, então a página rola com o dedo); a borracha usa a cobertura da forma do traço; desfazer reverte desenho e apagamento (`AnnotationHistory`, comum, só em memória). Quatro testes instrumentados passam no emulador (caneta desenha, dedo ignorado, desfazer, borracha com desfazer, mais recriar a atividade). Achados: (1) sem `eagerInit()` a segunda vista no mesmo processo nunca entrega o traço pronto; (2) o caminho de baixa latência (front buffer) é instável na GPU de software do emulador, então ali se usa o auxiliar de alta latência da própria biblioteca e o tablet real mantém o de baixa latência; (3) cada teste roda em processo próprio (Android Test Orchestrator). Fora do escopo desta prova: zoom, persistência e seleção de texto (R5). **Pendente humano (T-8.6, SM-5):** comparar a latência com um app de anotação nativo no tablet real.

### Matriz de requisitos para componentes

| Requisito | Componentes e ADR |
|---|---|
| FR-1, FR-10, FR-13 | todos os módulos, build e CI (ADR-3, ADR-5) |
| FR-2, FR-3, FR-8 | `core`, `data` (ADR-1, ADR-2) |
| FR-4 | `ui` (ADR-4) |
| FR-5 | `core` (ADR-6), fixtures (ADR-3) |
| FR-6 | `androidApp` (ADR-8) |
| FR-7, FR-12 | `core`, fixtures (ADR-7, ADR-3) |
| FR-9 | `core`, `data` (ADR-2) |
| FR-11 | documento de paridade (sem componente de código) |

### Assumptions & open questions

- A-9 (2.6): o SQLDelight consegue abrir o `workspace.db` real com FTS5 e WAL nos dois drivers; se falhar, troca-se por Room KMP (ADR-1) — confirmed: yes (gate 2.6)
- A-10 (2.6): a versão do algoritmo do `ts-fsrs` 6 é FSRS-6; confirmar no Unit de FSRS — confirmed: yes (gate 2.6)
- A-11 (2.6): o arquivo de trava `.mind-writer.lock` ainda não existe no Electron; entra no backlog como BL-23 e nesta intent o app novo só lê — confirmed: yes (gate 2.6)
- Aberta: se o formato dos `.sq` pode ser gerado a partir das migrações em vez de escrito à mão (decidir no Unit de banco).

## 2.7 Units of work

Dez Units, em ordem de dependência e de risco. O UNIT-1 é o **walking skeleton**: a menor fatia que compila e abre nos três alvos, e que o autor aprova antes de seguirmos. Os riscos que podem reprovar a intent (banco, FSRS, LaTeX) vêm cedo; a caneta, que depende do tablet, vem por último (A-3).

### Units

| Unit | Propósito | Cobre (FR, NFR) | Escopo | Definition of Done |
|---|---|---|---|---|
| UNIT-1 | Walking skeleton de build | FR-1, FR-13; NFR-3, NFR-4, NFR-5, NFR-9 | Projeto Gradle `kmp/` com wrapper, catálogo de versões e módulos `core`, `data`, `ui`, `desktopApp`, `androidApp`; janela desktop e app Android com uma tela mínima; Spotless, detekt, Kover e verificação de cabeçalho ligados; ADR-5 atualizada com as versões fixadas; relatório de licenças das dependências | Build limpo nos três alvos; o app abre no Linux, no Windows e no emulador; `check` falha com arquivo sem cabeçalho; o autor aprova o esqueleto |
| UNIT-2 | Fixtures de paridade e contrato do skeleton | FR-7, FR-12 | `scripts/make-parity-fixtures.ts` (vetores FSRS com fuzz desligado, fixtures de contrato válidas e inválidas, banco de teste com dados fictícios nas migrações 0000 a 0008); DTOs `@Serializable`, `Result`, erros e versão em `core`; gerador do `channel-catalog.md` | Geração determinística (rodar duas vezes dá o mesmo resultado); testes de contrato verdes aceitando as válidas e rejeitando as inválidas com o mesmo código; catálogo cobre todos os canais |
| UNIT-9 | CI nos três alvos | FR-10 | Jobs de Linux, Windows e Android para `kmp/` (lint, testes, build de debug), separados dos do Electron | Um push roda os três jobs e falha se um passo falhar |
| UNIT-3 | Banco e abertura de workspace | FR-2, FR-3, FR-8; NFR-1, NFR-2, NFR-7 | SQLDelight no `data`; migrações compartilhadas aplicadas com `_migrations`; teste de paridade de schema; porta `WorkspaceStore`; abrir em somente leitura, listar itens, recusar versão desconhecida; FTS5 e WAL provados nos dois drivers | Teste de hash idêntico antes e depois (incluindo `-wal` e `-shm`); 10 mil itens listados em até 2 s; `core` não importa o driver; a ADR-1 registra o resultado |
| UNIT-4 | Agendamento FSRS | FR-5 | Interface de agendador em `core`; teste da `FsrsKt` (licença e paridade) com os vetores congelados e, se falhar, port do `ts-fsrs` | Os vetores batem exatamente; a ADR-6 registra a decisão e a licença |
| UNIT-5 | Card com Markdown e LaTeX | FR-4 | Avaliação das bibliotecas candidatas contra o conjunto de cards de referência, no desktop e no Android; tela de card; plano B (KaTeX em WebView ou JCEF) só se nenhuma passar | O conjunto de referência renderiza nos dois alvos; o autor aprova a qualidade; a ADR-4 registra a escolha |
| UNIT-7 | Convívio com o Electron | FR-9 | Regra de trava `.mind-writer.lock`, modo somente leitura e aviso na interface; teste com trava simulada | Com a trava presente o app abre só leitura e avisa; nada é gravado; a ADR-2 atualizada |
| UNIT-6 | Fatia ponta a ponta | (integra FR-2, FR-4, FR-5; NFR-6) | Escolher um workspace, listar itens, abrir um card, avaliar com o FSRS (resultado só exibido) em desktop e Android; revisão de que não há porta de rede aberta nem dados pessoais nos testes | SM-1 a SM-4 demonstrados de ponta a ponta; revisão de NFR-6 registrada |
| UNIT-10 | Matriz de paridade | FR-11 | Documento com as 16 áreas do app atual, a intent R-n de destino e a situação de cada uma | Todas as áreas têm destino; o autor revisa |
| UNIT-8 | PDF com caneta no tablet | FR-6; NFR-8 | `PdfRenderer` com camada `androidx.ink`, desenhar, apagar e desfazer, só em memória; comparação lado a lado com um app de anotação nativo | Funciona no emulador; SM-5 fecha com o tablet real (pendência humana possível, A-3); a ADR-8 registra o resultado |

### Ordem de dependência

```mermaid
flowchart LR
  U1["UNIT-1 skeleton de build"] --> U2["UNIT-2 fixtures e contrato"]
  U1 --> U9["UNIT-9 CI"]
  U1 --> U5["UNIT-5 LaTeX e Markdown"]
  U1 --> U8["UNIT-8 PDF e caneta"]
  U2 --> U3["UNIT-3 banco"]
  U2 --> U4["UNIT-4 FSRS"]
  U2 --> U10["UNIT-10 matriz de paridade"]
  U3 --> U7["UNIT-7 convívio"]
  U3 --> U6["UNIT-6 ponta a ponta"]
  U4 --> U6
  U5 --> U6
```

Ordem topológica sugerida: UNIT-1, UNIT-2, UNIT-9, UNIT-3, UNIT-4, UNIT-5, UNIT-7, UNIT-6, UNIT-10, UNIT-8. O grafo é acíclico; UNIT-8 é o último de propósito, porque só fecha com o tablet.

### Mapa história para Unit

| História | Unit dona | Verificações em outros Units |
|---|---|---|
| US-1 | UNIT-1 | |
| US-2 | UNIT-3 | UNIT-6 (de ponta a ponta) |
| US-3 | UNIT-5 | UNIT-6 |
| US-4 | UNIT-4 | UNIT-6 |
| US-5 | UNIT-8 | |
| US-6 | UNIT-2 | AC2 (interface de banco) verificado também no UNIT-3 |
| US-7 | UNIT-7 | |
| US-8 | UNIT-9 | |
| US-9 | UNIT-10 | |

### Mapa requisito para Unit dono

| Requisito | Unit |
|---|---|
| FR-1, FR-13 | UNIT-1 |
| FR-7, FR-12 | UNIT-2 |
| FR-2, FR-3, FR-8 | UNIT-3 |
| FR-5 | UNIT-4 |
| FR-4 | UNIT-5 |
| FR-9 | UNIT-7 |
| FR-6 | UNIT-8 |
| FR-10 | UNIT-9 |
| FR-11 | UNIT-10 |

NFR-1, NFR-2 e NFR-7 no UNIT-3; NFR-3, NFR-4, NFR-5 e NFR-9 no UNIT-1 (e mantidos pela CI do UNIT-9); NFR-6 no UNIT-6; NFR-8 no UNIT-8.

### Assumptions & open questions

- A-12 (2.7): o conjunto de cards de referência (UNIT-5) e o banco de teste (UNIT-2) usam só texto fictício (M-2) — confirmed: yes (gate 2.7)
- A-13 (2.7): a CI (UNIT-9) vem logo depois do UNIT-2, antes dos Units de risco, para pegar quebras cedo; os jobs do Android só compilam e rodam testes de unidade, sem emulador — confirmed: yes (gate 2.7)

## 2.8 Contracts

Contratos entre componentes e entre Units desta intent, e o que fica fixado para as intents seguintes. Eles seguem o vocabulário do núcleo atual (`Result`, códigos de erro, versão) para a sincronização (R3) e o resto da migração não precisarem traduzir. [src: src/core/contracts/result.ts, errors.ts, channels.ts]

### 1. API do núcleo (`core`, em processo)

Não há IPC no app novo (M-9): `CoreApi` é uma interface Kotlin com funções `suspend`. O subconjunto do skeleton espelha canais existentes e acrescenta uma abertura de workspace que o Electron não tem.

```kotlin
interface CoreApi {
    /** Mirrors `workspace:list`. Reads the `workspace` table of `app.db`. */
    suspend fun listWorkspaces(): Result<WorkspaceList>

    /** New. Opens `workspaces/<folder>/workspace.db` read-only after checking its migrations. */
    suspend fun openWorkspace(workspaceId: Int): Result<WorkspaceSession>

    /** Mirrors `items:list`. */
    suspend fun listItems(workspaceId: Int): Result<ItemList>

    /** Like `study:next` with `itemId` set: one card with its pieces and the four previews. */
    suspend fun cardView(workspaceId: Int, itemId: Int): Result<CardView>

    /** What a rating would do to the card (computed, not saved). Added in the end-to-end unit. */
    suspend fun previewReview(workspaceId: Int, itemId: Int, rating: Rating): Result<ReviewOutcome>
}

interface Scheduler {
    /** Applies a rating and returns the new state; never modifies the input. */
    fun review(state: CardSchedule?, rating: Rating, nowMs: Long): CardSchedule
    /** Milliseconds until the card is due again, per rating, without saving anything. */
    fun preview(state: CardSchedule?, nowMs: Long): Map<Rating, Long>
}
```

| Tipo | Campos (nomes iguais aos do TypeScript) | Observação |
|---|---|---|
| `WorkspaceInfo` | `id: Int`, `name`, `createdAt` | `id` é inteiro e o `app.db` guarda também `folder` e `nameKey` |
| `ItemInfo` | `id`, `kind`, `subtype`, `front`, `back`, `status`, `topicId?`, `topic?`, `materialId?`, `material?`, `edited`, `createdAt`, `origin`, `sourceTitle`, `sourcePage?`, `hasPdf` | igual a `items:list`; `front` e `back` vêm de `item.payload_json` |
| `CardView` | `itemId`, `subtype`, `topic?`, `sourceTitle`, `sourcePage?`, `isNew`, `front: List<Piece>`, `back: List<Piece>`, `previews: Map<1..4, String>` | `Piece(text, hit)`; imagens ficam para a R4 |
| `CardSchedule` | `fsrsJson`, `due`, `state`, `reps`, `lapses` | `fsrsJson` é o cartão do `ts-fsrs` em JSON com datas ISO-8601 (`due`, `last_review`) |
| `Rating` | `AGAIN=1`, `HARD=2`, `GOOD=3`, `EASY=4` | |

O contrato fixa estas regras de agendamento, observadas no código atual [src: src/core/study/scheduler.ts]: a coluna `reps` é `reps anterior + 1`; `lapses` sobe só quando a nota é `AGAIN` e o cartão estava em revisão (`state = 2`); o dia de estudo vira às 04:00 locais. O Kotlin precisa **ler e escrever o mesmo `fsrs_json`** (campos, formato de data) para que os dois apps possam alternar sobre o mesmo cartão.

### 2. Portas (`core` exige, `data` implementa)

```kotlin
interface AppStore {
    suspend fun workspaces(): List<WorkspaceRow>          // table `workspace` of app.db
    suspend fun appliedMigrations(): List<String>         // ids in `_migrations`
}

interface WorkspaceStore : AutoCloseable {
    suspend fun appliedMigrations(): List<String>
    suspend fun items(): List<ItemRow>                    // `item` joined with topic and source
    suspend fun cardState(itemId: Int): CardScheduleRow?  // table `card_state`
}
```

O modo de abertura é sempre somente leitura nesta intent (`PRAGMA query_only`). Gravar (R4) acrescenta métodos sem mudar os existentes. `core` nunca importa SQLDelight, JDBC ou Android.

### 3. Regras de abertura e trava (ADR-1 e ADR-2)

1. A pasta de dados é `MIND_DATA_DIR`, ou `~/.config/mind` no Linux e `%APPDATA%\mind` no Windows (como no Electron). No Android a pasta é a do próprio app; o banco chega por cópia de teste agora e por sincronização na R3.
2. `appliedMigrations()` precisa estar contido nos ids que o app conhece (`0000_init.sql` a `0008_item_images.sql` no workspace; `0000_init.sql` no `app.db`). Qualquer id desconhecido devolve `ARCHIVE_INCOMPATIBLE`, sem abrir para uso nem alterar o arquivo. Ids que o app conhece e o banco ainda não aplicou são tratados como banco antigo: nesta intent recusa-se também (sem migrar), com a mesma mensagem.
3. Arquivo de trava `<dados>/.mind-writer.lock`, JSON `{"app":"electron|kmp","pid":123,"startedAt":"<ISO-8601>","version":"0.10.0"}`. Se existir e o `pid` estiver vivo, `openWorkspace` devolve sucesso em somente leitura com `warnings: ["WRITER_ACTIVE"]`; se o `pid` não existir mais, a trava é tratada como velha e ignorada. Como o Electron ainda não cria a trava (BL-23), a ausência do arquivo não prova que ninguém está escrevendo; por isso a leitura é sempre somente leitura nesta intent.

### 4. Resultado, erros e versão

| Item | Regra |
|---|---|
| `Result<T>` | `Ok(data)` ou `Fail(error)`, serializado como `{ "ok": true, "data": … }` ou `{ "ok": false, "error": { "code", "message", "fields"? } }`, igual ao atual |
| Códigos de erro | os 31 atuais de `ERROR_CODES`, com os mesmos nomes; um teste compara o enum Kotlin com a lista do TypeScript e falha se faltar algum. Códigos novos só entram nos dois lados ao mesmo tempo |
| Avisos | campo opcional `warnings: List<String>` ao lado de `data`, só no Kotlin por enquanto (`WRITER_ACTIVE`); não existe no TypeScript e não é serializado para o Electron |
| Mensagens | pt-BR, seguras para mostrar ao usuário (`message`), como hoje |
| Versão | `CONTRACT_VERSION` continua em 2 e mudanças são **aditivas** enquanto o Electron existir (campos opcionais novos, canais novos); mudança incompatível exige nova versão e atualização das fixtures |
| JSON | nomes em camelCase como no TypeScript; datas ISO-8601 em UTC; ids inteiros; campos desconhecidos na entrada são rejeitados (`strict`) |

### 5. Formato das fixtures de paridade (`fixtures/parity/`)

Geradas por `scripts/make-parity-fixtures.ts` a partir do núcleo TypeScript; não se editam à mão (M-11); a geração é **determinística** (relógio fixo, sem sorteio, chaves ordenadas, sem data de geração no conteúdo).

| Arquivo | Conteúdo |
|---|---|
| `fsrs/vectors.json` | `tsFsrsVersion`, parâmetros usados (`desiredRetention`, `enableFuzz = false`, `maximumInterval`, `learningSteps`, `relearningSteps`) e `cases[]` com `id`, `now`, `before` (`CardSchedule` ou `null`), `rating`, `after` e `previews`; cobre cartão novo, aprendizado, revisão, esquecimento e as quatro notas |
| `contract/<canal>.json` | `valid[]` e `invalid[]`; cada caso traz `id`, `payload` e, nos inválidos, o `code` esperado (`VALIDATION_ERROR`) |
| `migrations/known.json` | ids das migrações de `workspace` e de `app` conhecidas |
| `db/sample/` | `app.db` e `workspaces/1/workspace.db` gerados aplicando as migrações reais com **dados fictícios** (M-2), e `manifest.json` (ids aplicados, contagem de itens, hash do arquivo) |
| `catalog/channels.json` | os 119 nomes de `channel-names.ts` com entrada e saída resumidas |

### 6. Catálogo de canais para as próximas intents

O gerador produz `channel-catalog.md` e `channels.json` a partir de `channel-names.ts` e do mapa `fixtures/parity/catalog-map.json` (mantido à mão); ele falha se um canal ou evento ficar sem destino. A contagem foi **conferida no UNIT-2**: `channel-names.ts` tem **115 canais e 5 eventos** (a primeira versão deste documento somava 119 porque contava os eventos como canais).

| Destino | Prefixos | Canais |
|---|---|---|
| R4 estudo | `workspace` (6), `today` (1), `study` (5), `practice` (10), `pretest` (4), `errors` (2), `topics` (4), `stats` (3), `time` (12), `window` (2) | 49 |
| R5 leitor | `reader` (8) | 8 |
| R6 ingestão e geração | `material` (11), `generation` (5), `review` (8), `import` (5), `items` (3), `selection` (2), `source` (1), `assist` (1), `image` (4), `embeddings` (3), `settings` (7) | 50 |
| R7 assistente | `chat` (3) | 3 |
| R8 paridade e corte | `update` (5) | 5 |

Total: 115 canais. Eventos (5): `window:focus-requested` e `time:changed` vão para a R4, `job:progress` e `job:finished` para a R6, `update:available` para a R8. Itens de `workspace` ligados a backup (`export`, `import`) e `settings` (chave do provedor, consentimento) têm destino fixado aqui, mas as regras de sincronização da R3 os excluem do que viaja entre dispositivos.

### 7. Refinamentos do UNIT-2 (2026-11-28)

- **`fsrs_json` (A-14).** O JSON do cartão do `ts-fsrs` 6.0.0 tem os campos `due`, `stability`, `difficulty`, `scheduled_days`, `reps`, `lapses`, `learning_steps`, `state` e `last_review` (sem `elapsed_days`). As datas são sempre `toISOString()` (milissegundos de três dígitos e `Z`) e os números vêm arredondados pelo `ts-fsrs` (por exemplo, `stability` com quatro casas). O Kotlin precisa ler e escrever exatamente esse formato (UNIT-4).
- **Inteiros estritos.** O zod recusa `"1"` como inteiro; o kotlinx.serialization o aceita. Os DTOs usam `StrictIntSerializer` (aplicado por `@file:UseSerializers`) para as duas pontas concordarem.
- **DTOs do subconjunto.** `study:next` não modela `filter` nem `mix` ainda: um payload com eles é recusado até a R4.
- **Testes de paridade em `commonTest`.** A leitura da fixture é `expect fun readFixture`, com `actual` no desktop e nos testes de host do Android; assim o mesmo teste roda nos dois alvos (e, no futuro, em outros).
- **Cobertura.** O Kover exclui as classes `@Serializable` (membros gerados de `data class` viram ruído); os DTOs são exercitados pelos testes de paridade, e a cobertura medida do resto do `core` é de 95%.

### Assumptions & open questions

- A-14 (2.8): a paridade do FSRS (FR-5) inclui ler e escrever o `fsrs_json` do `ts-fsrs` e as regras de `reps` e `lapses`, não só o cálculo do próximo intervalo; os vetores do UNIT-2 cobrem isso — confirmed: yes (gate 2.8)
- A-15 (2.8): `warnings` fica só no Kotlin por enquanto; a R3 decide se vira parte do contrato compartilhado — confirmed: yes (gate 2.8)
- A-16 (2.8): nesta intent, banco antigo (com migrações a menos do que as conhecidas) também é recusado, sem migrar; migrar o banco é decisão da R4, quando o app passar a gravar — confirmed: yes (gate 2.8)
- O formato de data do `fsrs_json` foi conferido nas fixtures do UNIT-2 e no port do UNIT-4: sempre `toISOString()` (UTC, milissegundos). O tempo do `Scheduler` é em milissegundos desde a época (`Long`), sem tipo de data experimental.

## 3.x Per-Unit design

### UNIT-1 — Functional design, NFR e infraestrutura (nota única)

**Objetivo.** O menor corte ponta a ponta: `kmp/` compila e abre uma tela mínima no Linux, no emulador Android e (só compilação) no Windows, com lint, cobertura e cabeçalhos ligados. Nenhuma lógica de negócio.

**Estrutura de `kmp/`.**

```mermaid
flowchart LR
  subgraph kmp["kmp/ (build Gradle único)"]
    BL["build-logic: plugins de convenção"]
    CORE["core: KMP, desktop + android"]
    DATA["data: KMP, desktop + android"]
    UI["ui: KMP + Compose"]
    DESK["desktopApp: JVM, Compose Desktop"]
    AND["androidApp: com.android.application"]
  end
  BL -.-> CORE
  BL -.-> DATA
  BL -.-> UI
  UI --> CORE
  DATA --> CORE
  DESK --> UI
  AND --> UI
```

Setas cheias são dependências de código; as tracejadas são plugins de convenção. Neste Unit `data` fica vazio (só o módulo e um teste trivial) e `ui` só depende de `core` para mostrar `CONTRACT_VERSION`.

| Arquivo ou módulo | Conteúdo no UNIT-1 |
|---|---|
| `kmp/settings.gradle.kts`, `build.gradle.kts`, `gradle.properties` | módulos, repositórios, toolchain JDK 21 com resolver, cache do Gradle |
| `kmp/gradle/libs.versions.toml`, `gradle/wrapper/` | catálogo de versões e wrapper fixos |
| `kmp/build-logic/` | plugins de convenção: biblioteca KMP (alvos `desktop` JVM e `android`), Compose, qualidade (Spotless, detekt, Kover) |
| `kmp/core` | `CONTRACT_VERSION = 2` e um teste em `commonTest` |
| `kmp/data` | módulo vazio com um teste trivial (o SQLDelight entra no UNIT-3) |
| `kmp/ui` | `App()` Compose: nome do app e a versão do contrato; teste de composição |
| `kmp/desktopApp` | `main()` com `application { Window { App() } }`; empacotamento Windows e Linux só configurado |
| `kmp/androidApp` | `MainActivity`, manifesto, `applicationId = com.luk3rr.mind` (domínio `luk3rr.com` ao contrário; o Electron mantém o `appId` `com.luk3rr.mind`) |
| `kmp/README.md` | comandos de build, execução e verificação (pt-BR) |

**Versões candidatas** (verificadas nos repositórios em 2026-11-28; a ADR-5 recebe as versões que realmente compilarem): Kotlin 2.4.21, Compose Multiplatform 1.12.2, AGP 9.5.x, Gradle 9.x, JDK 21 por toolchain, `compileSdk` e `targetSdk` 35, `minSdk` 30. O Kotlin 2.4 declara compatibilidade com Gradle até a série 9.5; se o AGP 9.5 exigir mais, usa-se a menor versão do Gradle que satisfaça os dois. Spotless, detekt, Kover e o relatório de licenças entram nas versões compatíveis com o Kotlin 2.4 que o build aceitar, e cada escolha é registrada na ADR-5.

**Pontos do AGP 9 que moldam o build.** O AGP 9 traz o suporte ao Kotlin embutido (sem o plugin `org.jetbrains.kotlin.android`), e módulos KMP com alvo Android usam o plugin de biblioteca multiplataforma do Android (`com.android.kotlin.multiplatform.library`, bloco `android { … }` dentro de `kotlin {}`), não o `com.android.library` clássico. O `androidApp` é um módulo de aplicação separado que depende de `ui`. A forma exata é confirmada contra a documentação ao montar o build; se divergir, a nota é corrigida e a ADR-5 registra o motivo.

**Verificações de qualidade (NFR).**

| NFR | Como entra no UNIT-1 |
|---|---|
| NFR-3 cobertura | Kover com mínimo de 80% de linhas no `core`; `koverVerify` falha abaixo disso (teste negativo na T-1.9) |
| NFR-4 licença | relatório das dependências resolvidas e revisão manual contra a AGPL; se não houver plugin compatível com o Gradle 9, um script próprio lê as POMs; resultado em `kmp/LICENSES.md` |
| NFR-5 reprodutibilidade | wrapper e catálogo fixos; `./gradlew clean build` num checkout limpo |
| NFR-9 manutenibilidade | `spotlessCheck` e `detekt` sem violações; cabeçalho em todo `.kt` e `.kts` |

**Cabeçalhos.** O script `scripts/check-headers.mjs` passa a incluir `kmp/` e as extensões `.kt` e `.kts`, ignorando `build/`, `.gradle/` e `.kotlin/`; o cabeçalho é o mesmo bloco `/* … */` com `Filename`, `Created on` (por exemplo, `November 28, 2026`) e `Author`. A verificação entra no `pnpm lint`, que já chama o script, e no pre-commit. Tem teste Vitest com arquivo sem e com cabeçalho (T-1.10).

**Infraestrutura local (3.4).**

| Item | Estado |
|---|---|
| Android SDK | já instalado pelo autor em `~/Android/Sdk` (plataforma 35, build-tools 35.0.0, imagem `google_apis` x86_64) [src: X-1] |
| Emulador `tablet` | Pixel Tablet, Android 15, `emulator-5554` online |
| `ANDROID_HOME` | não está definido em shells não interativos; o build lê `sdk.dir` de `kmp/local.properties` (ignorado pelo git) |
| JDK | o Gradle baixa o JDK 21 por toolchain; o JDK 25 do sistema só roda o Gradle |
| `.gitignore` | acrescentar `kmp/.gradle/`, `kmp/**/build/`, `kmp/.kotlin/`, `kmp/local.properties` |
| Efeito sobre o Electron | nenhum: `pnpm` não lê `kmp/`; o único arquivo compartilhado alterado é `scripts/check-headers.mjs` |

**Achado para o UNIT-2.** O `.gitignore` atual ignora `*.db`, `*.db-*` e `data/`; o banco de exemplo de `fixtures/parity/db/sample/` seria ignorado. O UNIT-2 precisa de uma exceção (`!fixtures/parity/**/*.db`) ou de gerar o banco só na hora do teste. A decisão fica para o design do UNIT-2.

**Como o UNIT-1 será verificado.** A parte do Electron do comando aprovado (`pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage`) e, assim que o wrapper existir, `cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug`. Além disso: `./gradlew :desktopApp:run` abre a janela, e `./gradlew :androidApp:installDebug` mais `adb shell am start` abre o app no emulador, com capturas de tela para o seu aprovo do esqueleto.

### Assumptions & open questions

- A-17 (3.1): `minSdk = 30`; o UNIT-3 revisa se o FTS5 do SQLite do Android exigir. `compileSdk` passou a 37 e `targetSdk` ficou em 35, pelas exigências do Compose 1.12 — confirmed: yes (gate 3.1 do UNIT-1; compileSdk corrigido no build)
- A-18 (3.1): as versões candidatas acima podem mudar na hora do build; o que compilar é o que vale e vai para a ADR-5 — confirmed: yes (gate 3.1 do UNIT-1; versões registradas na ADR-5)

### UNIT-2 — Functional design, NFR e infraestrutura (nota única)

**Objetivo.** Fixtures de paridade geradas pelo núcleo TypeScript e o contrato do skeleton em Kotlin, provados por testes dos dois lados. Sem decisão nova de design: segue o § 2.8.

| Decisão | Escolha |
|---|---|
| De onde vêm os resultados esperados | do próprio núcleo: `createCore` com relógio fixo e o roteador real (`createHandlers` e `createRouter`), sem reimplementar as regras no gerador |
| Determinismo | relógio e datas fixos, ids por ordem de inserção, `_migrations.applied_at` fixado, pasta do workspace renomeada para `sample` e cópia compacta com `VACUUM INTO` em modo WAL; duas execuções geram arquivos idênticos |
| Banco versionado | os dois `.db` ficam no repositório (cerca de 220 KB); o `.gitignore` ganhou a exceção `!fixtures/parity/**/*.db` (achado do UNIT-1) |
| Dados | só texto inventado (M-2): fotossíntese, respiração, energia; nada de pessoa ou workspace real |
| Banco grande | `pnpm fixtures:parity --items 10000 --out <pasta>` gera um workspace grande só para o teste de desempenho do UNIT-3; não é versionado |
| Contrato em Kotlin | DTOs `@Serializable` em `core`, `Result`, `ErrorCode` com os 31 códigos, `Contract.decode` que devolve `VALIDATION_ERROR` para o que quebra o esquema ou uma regra |
| Fixtures nos testes Kotlin | tarefa Gradle `:core:syncParityFixtures` copia `fixtures/parity` para os recursos de teste do desktop e do host Android |
| Verificação extra | o teste Vitest compara a pasta versionada com o que o gerador produz agora (falha se ficar defasada) |

NFR do Unit: reprodutibilidade (determinismo provado por teste), privacidade (dados inventados) e portabilidade (testes de paridade em `commonTest`). Não há infraestrutura nova.

### UNIT-3 — Functional design, NFR e infraestrutura (nota única)

**Objetivo.** Abrir um `workspace.db` do MIND atual em somente leitura, recusar versões de migração que o app não conhece e listar os itens com o mesmo resultado do `items:list` do TypeScript. É o Unit que prova o risco R-3 (SQLDelight, FTS5 e WAL nos dois drivers).

```mermaid
sequenceDiagram
  participant UI as ui (UNIT-6)
  participant API as core: DefaultCoreApi
  participant F as StoreFactory (data)
  participant A as AppStore
  participant W as WorkspaceStore
  UI->>API: openWorkspace(id)
  API->>F: openApp(dataDir)
  F-->>API: AppStore (app.db, somente leitura)
  API->>A: workspaces(), appliedMigrations()
  API->>F: openWorkspace(dataDir, folder)
  F-->>API: WorkspaceStore (workspace.db, somente leitura)
  API->>W: appliedMigrations()
  alt id desconhecido ou migração faltando
    API->>W: close()
    API-->>UI: Fail(ARCHIVE_INCOMPATIBLE)
  else igual ao conhecido
    API-->>UI: Ok(WorkspaceSession, readOnly)
  end
  UI->>API: listItems(id)
  API->>W: items()
  API-->>UI: Ok(ItemList)
```

| Decisão | Escolha |
|---|---|
| Biblioteca | SQLDelight 2.4.1; o plugin funcionou com o AGP 9.5.3, o Kotlin 2.4.21 e o plugin KMP do Android (build dos dois alvos) |
| Bancos | dois: `AppDatabase` (`workspace`) e `WorkspaceDatabase` (`material`, `chunk`, `topic`, `generation_run`, `item`, `card_state`); `_migrations` é lida com SQL direto no driver |
| Fonte do SQL | as migrações `.sql` do Electron são copiadas para código Kotlin gerado (`GeneratedMigrations`) por uma tarefa Gradle, e os ids conhecidos saem delas; os `.sq` declaram só as tabelas usadas, com as colunas na ordem do `PRAGMA table_info`, e um teste compara cada tabela com a do banco real |
| FTS5 | fora dos `.sq` (a tabela virtual vem das migrações); consultada por SQL direto nos testes, no desktop e no emulador |
| Motor SQLite | o SQLite **empacotado** (`androidx.sqlite:sqlite-bundled`) nos dois alvos, por um driver do SQLDelight em código comum (`BundledSqlDriver`); o SQLite do Android não tem FTS5 (achado do emulador) |
| Somente leitura | a conexão é aberta com `SQLITE_OPEN_READONLY`, nos dois alvos: o arquivo nunca é escrito; o driver padrão do Android foi descartado porque grava a versão do schema no arquivo |
| Regras de abertura | em `core`, não em `data`: id de migração desconhecido ou faltando devolve `ARCHIVE_INCOMPATIBLE` (A-16) e fecha o banco; pasta ausente devolve `WORKSPACE_NOT_FOUND` |
| `hasPdf` | `chunk_id` e `source_page` presentes e o material do trecho com `kind = 'pdf'`, como `pdfSourceOf` |
| Texto do catálogo | `front` e `back` vêm do `payload_json` (`statement` e `explanation` nas questões) e são cortados em 400 caracteres, como o `catalog()` |

**Verificações (NFR).** NFR-2: hash do arquivo `.db` igual antes e depois, e o que acontece com `-wal` e `-shm` registrado. NFR-1: 10 mil itens em até 2 s (banco gerado por `pnpm fixtures:parity --items 10000`). NFR-7: dependências só de JVM ficam em `desktopMain` e `androidMain`; `core` e o código comum do `data` não importam driver. A prova no Android roda como teste instrumentado no emulador (`make kmp-device-test`).

### Assumptions & open questions

- A-19 (3.1): a leitura só leitura vale nos dois alvos pelo flag `SQLITE_OPEN_READONLY`; o hash e o WAL vazio foram conferidos no desktop e no emulador — confirmed: yes (resolvida no UNIT-3, com a troca do driver aprovada pelo autor)

### UNIT-4 — Functional design, NFR e infraestrutura (nota única)

**Objetivo.** O agendamento FSRS do app novo, com o resultado exato do núcleo atual (SM-4). A ADR-6 mandava testar a `FsrsKt` e, se falhasse, portar o `ts-fsrs`; a leitura do código da `FsrsKt` bastou para decidir (ver ADR-6).

| Decisão | Escolha |
|---|---|
| Origem | porte do `ts-fsrs` 6.0.0 (MIT) para Kotlin comum, com aviso de copyright em `THIRD-PARTY-NOTICES.md` |
| Escopo do porte | o que o app usa: modelo FSRS-6 com os 21 pesos padrão, agendador básico (etapas de aprendizado ligadas), retenção, intervalo máximo e etapas configuráveis. Fora: fuzz (R4), pesos personalizados, agendador de longo prazo, retrocesso (`rollback`) |
| Tempo | milissegundos desde a época (`Long`); sem `Instant` experimental; datas ISO-8601 escritas e lidas por funções próprias |
| Fidelidade | `Math.round` de JavaScript (metade para cima), diferença de dias UTC, números inteiros sem fração, chaves do JSON na ordem do original |
| Interface | `Scheduler` e `CardSchedule` em `core.study`; `FsrsScheduler` implementa com a contabilidade do TypeScript (`reps` mais um por revisão, `lapses` só ao esquecer um cartão em revisão) |
| Verificação | teste comum que roda os 31 vetores (nos dois alvos), testes unitários dos ramos que os vetores não cobrem e o detekt com `MagicNumber` dispensado só no pacote do port |

### Assumptions & open questions

- A-20 (3.1): o JSON de cartões gravados por versões antigas do `ts-fsrs` (com `elapsed_days`) é lido, mas o campo extra é descartado ao reescrever; o JSON deixa de ser idêntico byte a byte nesse caso, e o agendamento não muda — confirmed: no (tratar na R4, que passa a gravar)

### UNIT-5 — Functional design, NFR e infraestrutura (nota única)

**Objetivo.** Provar o risco R-1 (SM-3): cards com Markdown e LaTeX legíveis no desktop e no Android, comparados com o KaTeX do app atual, e escolher a biblioteca (ADR-4).

| Decisão | Escolha |
|---|---|
| Conjunto de referência | nove cards com texto inventado em `ReferenceCard.kt` (estilos, listas, código, tabela, fórmulas em linha e em bloco, fórmula junto de texto); é código, não arquivo, para ser o mesmo nos dois alvos |
| Tela de avaliação | `CardGallery` numa aba "Cards" do `App` (`-Pmind.tab=cards` no desktop e `--es tab cards` no Android abrem direto nela, para capturas) |
| Candidata | `huarangmeng/Markdown` 1.7.3, a única que reúne Markdown e LaTeX com a nossa toolchain; as outras ficam como reserva |
| Critérios | funciona no desktop e no Android; cobre o conjunto de referência; licença compatível com a AGPL (todas as 174 dependências são Apache-2.0 ou MIT); mantida (publicação de ontem); sem rede nos usos do app |
| Fora do Unit | a tela de card com `Piece(text, hit)` e a prévia FSRS é do UNIT-6 |

### Assumptions & open questions

- A-21 (3.1): a qualidade visual é julgada pelo autor nas capturas em `screenshots/unit5-*.png` (gate humano T-5.8); o retângulo de fundo das fórmulas é aceito como defeito cosmético — confirmed: yes (gate T-5.8, 2026-11-28)

### UNIT-7 — Functional design, NFR e infraestrutura (nota única)

**Objetivo.** Aplicar a ADR-2 nesta intent: o app novo só lê, e avisa quando outro app pode estar escrevendo os mesmos dados.

| Decisão | Escolha |
|---|---|
| Onde fica a regra | em `core` (`DefaultCoreApi`), com a leitura do arquivo e o teste de processo vivo atrás de `StoreFactory` (`writerLockText` e `processAlive`) |
| Formato da trava | o do § 2.8: `{"app","pid","startedAt","version"}`; `version` é opcional e campos desconhecidos são ignorados |
| Avisos | `Result.Ok.warnings` com `WRITER_ACTIVE`; só no Kotlin (A-15); o aviso repete a cada abertura |
| Processo vivo | desktop: `ProcessHandle.of(pid)`; Android: `false` |
| Interface | `WriterActiveBanner` com o texto em pt-BR; a tela que o usa vem no UNIT-6 |
| Refatoração | o mapeamento de itens saiu do `DefaultCoreApi` para `ItemCatalog` (limite de funções por classe do detekt) |

### Assumptions & open questions

- A-22 (3.1): sem a trava no Electron (BL-23), a ausência do arquivo não prova que ninguém escreve; por isso o app novo nunca grava nesta intent — confirmed: yes (decisão da ADR-2 e da A-11)

### UNIT-6 — Functional design, NFR e infraestrutura (nota única)

**Objetivo.** A fatia ponta a ponta: escolher a pasta de dados, listar workspaces e itens, abrir um card e ver a prévia das quatro notas, nos dois alvos e com o núcleo real (SM-1 a SM-4).

```mermaid
flowchart LR
  F["Pasta de dados"] --> W["Workspaces"] --> I["Itens"] --> C["Card: Markdown, LaTeX e prévias"]
  C -->|"toque numa nota"| O["Próxima revisão (não gravado)"]
```

| Decisão | Escolha |
|---|---|
| Aba nova | "Estudo" em `App`, só aparece quando o app passa um `openCore`; a lógica vive em `StudyModel` (estado), testável sem tela |
| Núcleo | `CoreApi.cardView` e `previewReview` sobre `StudyService`; configurações do agendador vêm da tabela `meta` do workspace, com os padrões do app (fuzz ligado) |
| Fiação | `MindCore.open(pasta, relógio)` em `data`; o desktop usa `MIND_DATA_DIR` ou `~/.config/mind` (`%APPDATA%\mind` no Windows); o Android usa `files/mind` |
| Texto do card | peças `Piece(text, hit)`, com cloze; vira Markdown na tela |
| Somente leitura | a nota só calcula e mostra a próxima revisão; nada é gravado (A-16) |
| Banner | o `WriterActiveBanner` aparece quando o `openWorkspace` devolve `WRITER_ACTIVE` |
| Paridade | `cardView` é comparado com os quatro cards do `study:next` do TypeScript, no desktop e no emulador |

NFR-6: o código próprio não abre socket, não faz chamada de rede e o manifesto do Android não declara `INTERNET`; as dependências do Markdown trazem Coil e Ktor, mas nada as usa (a R4 deve bloqueá-las no desktop).
