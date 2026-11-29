# Design — kmp-lan-sync

## 1.6 Rough Mockups

Três telas novas, adaptáveis (trilho no desktop, barra inferior no tablet). Os textos são pt-BR. Toda ação tem botão; atalhos de teclado só no desktop [mem: M-22].

### Fluxo

```mermaid
flowchart LR
  Menu["Menu: Dispositivos"] --> Lista["Tela Dispositivos"]
  Lista -->|Parear| Parear["Parear: QR + código digitável"]
  Parear -->|aparelho confirma| Lista
  Lista -->|Sincronizar agora| Troca{"Comparar vetores"}
  Troca -->|um lado mais novo| Aviso["Aviso na Hoje: trocado"]
  Troca -->|iguais| Nada["Nada a trocar"]
  Troca -->|conflito| Conflito["Tela de conflito"]
  Conflito -->|escolher versão| Aviso
```

### Telas

Mockup navegável em `mockups/rough.html` (quatro telas: Dispositivos, Parear, Conflito, aviso na Hoje; desktop e tablet; tema claro e escuro; estados normal, vazio e erro). Os esboços em texto foram trocados por ele a pedido do autor.

## 2.1 Reverse Engineering

O codekb em `.aidlc/codekb/MIND/` segue atual para o Electron (`git diff ca35bd4 HEAD -- src` vazio). Li à mão só o que a sincronização toca: esquemas dos dois bancos, a pasta de arquivos de imagens e as travas do app novo.

### O que existe e o que isso decide

| Achado | Consequência para a sincronização |
|---|---|
| Cada workspace é uma pasta com `workspace.db` e `files/images/<hash>.<ext>`; os arquivos já têm nome por hash | A unidade de troca é o `workspace.db` (snapshot por backup do SQLite) mais os arquivos ausentes, comparados pelo nome |
| `app.db` tem `consent`, `setting`, `cost_ledger`, `model_price` e `workspace` (nomes e pastas) | As quatro primeiras tabelas são do dispositivo e nunca saem; só os nomes de `workspace` acompanham, sem o caminho da pasta |
| A chave do provedor de IA não está em banco; fica no cofre do sistema (`secrets.ts`) | Não há como vazar pelo snapshot; o teste SM-5 confere que nada disso aparece |
| `workspace.db` tem `meta` (chave e valor) e as tabelas de estudo (`attempt`, `card_state`, `review_log`, `item`, `topic`, `material`, ...) | O snapshot é o arquivo inteiro; o vetor de versões fica em linhas da tabela `meta` (sem mudar o esquema que o Electron lê; ver ADR-3 em 2.6) |
| O app novo escreve só em pasta marcada `.mind-kmp-data`, com trava de escritor (ADR-2) | Aplicar um snapshot é uma escrita: exige pasta marcada, trava livre e cópia de segurança antes |
| `data` já tem `MigrationRunner` e `GeneratedMigrations` | O snapshot recebido é verificado contra as migrações conhecidas antes de ser aplicado (esquema mais novo que o do app: rejeitar) |

### Componentes atuais e onde a sincronização entra

```mermaid
flowchart LR
  UI["ui: telas"] --> CORE["core: DefaultCoreApi, stores, serviços"]
  CORE --> DATA["data: SqlStores, BundledStoreFactory, MigrationRunner"]
  DATA --> DB[("workspace.db + files/images")]
  SYNC["sync (novo): protocolo, vetor de versões, snapshot"] -.-> CORE
  SYNC -.-> DATA
  NET["transporte (novo): Ktor TLS, mDNS"] -.-> SYNC
```

**Linha de base.** `pnpm test`, `allTests` e `koverVerify` verdes ao fim da R4b (156 arquivos e 1743 testes no Vitest; `core` 159, `data` 52, `ui` 72 testes no Kotlin; Kover 97,5%). Nenhuma falha prévia conhecida. [src: R4b, verification]

**Padrões a seguir.** Interfaces (portas) no `core`, implementações em `data` e plataformas; fixtures geradas pelo TypeScript e repetidas pelo Kotlin; `reopen.ts` para provar compatibilidade; detekt com limite de 11 funções por classe.

## 2.2 Practices Discovery

Herdadas das intents anteriores, sem mudança [mem: M-6, M-8, M-10, M-19, M-21, M-22]:

| Prática | Como vale aqui |
|---|---|
| Código, comentários, logs e commits em inglês; textos ao usuário em pt-BR | igual |
| Cabeçalho de três linhas nos arquivos de código novos | igual |
| Testes só em cópias temporárias, nunca nas fixtures congeladas nem em dados reais | os dois processos de teste usam pastas temporárias |
| Conventional Commits, um commit por Unit, explicado em palavras simples | autorização vale para esta intent |
| ktlint (120 colunas), detekt, Kover 80% no `core` | o código de protocolo e de versões fica no `core` e conta na cobertura; rede e mDNS ficam fora do `core` |
| Fixtures gravadas por um lado e repetidas pelo outro | os vetores de teste do protocolo ficam em `fixtures/sync/` como JSON estático e são lidos pelo Kotlin |
| Toda ação tem botão; dica de teclado só no desktop | telas novas seguem |

Novas nesta intent:

- P-1: a especificação do protocolo e do snapshot mora em `docs/sync-protocol.md`, com os vetores em `fixtures/sync/`; é o contrato, o código segue o documento.
- P-2: toda dependência nova entra em `THIRD-PARTY-NOTICES.md` com a licença conferida (compatível com AGPL).
- P-3: mensagens de rede nunca registram segredos, impressões digitais completas nem conteúdo dos dados nos logs.

## 2.6 Domain Design

### Modelo

```mermaid
erDiagram
  DEVICE ||--o{ PAIRED_DEVICE : "conhece"
  PAIRED_DEVICE ||--o{ SYNC_LINK : "liga"
  WORKSPACE ||--o{ SYNC_LINK : "participa"
  WORKSPACE ||--|| VERSION_VECTOR : "tem"
  WORKSPACE ||--o{ IMAGE_FILE : "contém"
  WORKSPACE ||--o{ SAFETY_COPY : "gera"
  DEVICE {
    string deviceId
    string name
    string certFingerprint
  }
  PAIRED_DEVICE {
    string deviceId
    string name
    string certFingerprint
    string lastAddress
    string lastSyncAt
  }
  SYNC_LINK {
    string syncWorkspaceId
    bool enabled
  }
  VERSION_VECTOR {
    map counters
  }
  SAFETY_COPY {
    string path
    string createdAt
    string reason
  }
```

| Conceito | Regra |
|---|---|
| Identidade do workspace entre aparelhos | `sync.workspace_id` (UUID) em `meta`, criado ao ligar a sincronização do workspace; o `id` inteiro do `app.db` é local |
| Vetor de versões | mapa `deviceId → contador` em `meta` (`sync.vector`), avança na mesma transação de cada gravação do app (ADR-3) |
| Comparação | `Equal` (iguais), `LocalNewer` (local ≥ remoto e diferente), `RemoteNewer` (remoto ≥ local e diferente), `Conflict` (nenhum domina o outro) |
| Estado local do aparelho | id, nome, certificado e chave, lista de pareados e ligações: tudo fica no `app.db` (`setting`) e num arquivo de identidade, nunca no snapshot (FR-15) |
| Snapshot | `workspace.db` consistente (`VACUUM INTO`) mais manifesto (id, esquema, vetor, tamanho e SHA-256) |
| Cópia de segurança | antes de substituir um banco, o antigo vai para `sync-backups/` dentro do workspace |

### Componentes

```mermaid
flowchart TB
  subgraph core["core (commonMain, sem JVM)"]
    VV["VersionVector e SyncDecision"]
    PROTO["Protocol: mensagens, manifesto, vetores de teste"]
    ENG["SyncEngine: decide, aplica, resolve conflito"]
    PORT["Portas: Transport, Discovery, SnapshotStore, SyncState, Identity"]
  end
  subgraph data["data / plataformas"]
    SNAP["SnapshotStore: VACUUM INTO, sha256, aplicar atômico"]
    STATE["SyncState em app.db setting e meta"]
    KTOR["Transport Ktor CIO + TLS fixado"]
    ID["Identity: certificado BouncyCastle e QR"]
    MDNS["Discovery: JmDNS e NsdManager"]
  end
  subgraph ui["ui"]
    DEV["Dispositivos, Parear, Conflito, aviso na Hoje"]
  end
  ENG --> PORT
  SNAP -.implementa.-> PORT
  STATE -.-> PORT
  KTOR -.-> PORT
  MDNS -.-> PORT
  ID -.-> PORT
  DEV --> ENG
```

### Decisões (ADR)

| ADR | Decisão | Motivo |
|---|---|---|
| ADR-3 | O vetor de versões vive em `meta` do `workspace.db` e avança na transação de cada gravação | atômico com o dado e viaja dentro do snapshot; não muda o esquema que o Electron lê [src: Q de 2.6] |
| ADR-4 | O protocolo é HTTP/1.1 sobre TLS 1.3 do JSSE (JDK e Android), com certificado auto-assinado fixado pela impressão digital e certificado de cliente obrigatório; todo o protocolo fica atrás das portas `PeerClient` e `SyncServer`. **Revisado no UNIT-4 (2026-11-29):** o plano era Ktor CIO, mas o servidor CIO não aceita certificado de cliente, e é ele que identifica o aparelho pareado; o JSSE faz isso sem dependência nova além do Bouncy Castle (só para gerar o certificado) | transporte trocável, spec neutra, segurança do pareamento [src: Q2 de 1.3] |
| ADR-5 | O snapshot é um `VACUUM INTO` do banco aberto, com SHA-256 no manifesto | cópia consistente sem parar o app |
| ADR-6 | A troca é por puxar: quem sabe que o outro está mais novo busca o snapshot; para enviar, avisa o outro, que busca | só um tipo de transferência; os dois lados são servidor e cliente |
| ADR-7 | Aplicar é atômico: arquivo temporário na pasta do workspace, checagens (hash, integridade, esquema), cópia de segurança, troca por renomeação sob a trava do workspace | NFR-5 |
| ADR-8 | Após conflito resolvido o vetor vira o máximo dos dois lados; manter a versão remota pode causar uma troca redundante que converge | simples e seguro |
| ADR-9 | A identidade do aparelho (chave privada) fica em arquivo da pasta de dados com permissão restrita; risco aceito, a pasta já guarda os estudos | sem cofre comum a desktop e Android nesta intent |

## 2.7 Units Generation

```mermaid
flowchart LR
  U1["UNIT-1 Especificação e vetores"] --> U2["UNIT-2 Núcleo: vetor, decisão, mensagens"]
  U2 --> U3["UNIT-3 Snapshot e gravação do vetor"]
  U2 --> U4["UNIT-4 Identidade, TLS e pareamento"]
  U2 --> U6["UNIT-6 Descoberta mDNS e IP manual"]
  U3 --> U5["UNIT-5 Motor de sincronização"]
  U4 --> U5
  U5 --> U7["UNIT-7 Telas"]
  U6 --> U7
  U7 --> U8["UNIT-8 Prova com dois processos, M-9, CI"]
```

| Unit | Entrega | FR e US que possui | Depende de |
|---|---|---|---|
| UNIT-1 | `docs/sync-protocol.md`, vetores em `fixtures/sync/` | FR-1, US-8, NFR-9 | nada |
| UNIT-2 | `VersionVector`, `SyncDecision`, mensagens e manifesto, oferta de pareamento (codec), leitura dos vetores | FR-2 | UNIT-1 |
| UNIT-3 | Vetor em `meta` avançando em toda gravação, `sync.workspace_id`, `SnapshotStore` (`VACUUM INTO`, SHA-256, aplicação atômica, cópia de segurança, checagem de esquema, arquivos por hash, trava) | FR-3, FR-4, FR-5, FR-15, FR-17, FR-18, US-7, NFR-4, NFR-5 | UNIT-2 |
| UNIT-4 | Identidade (certificado, impressão digital), transporte Ktor com TLS fixado, pareamento com segredo de uso único, porta só com a sincronização ativa | FR-7, FR-8, FR-9, FR-10, US-1, NFR-2, NFR-3, NFR-6 | UNIT-2 |
| UNIT-5 | `SyncState` (pareados, ligações), `SyncEngine` (decidir, puxar, avisar, conflito pendente, escolha, disparo automático e manual, registro de workspaces) | FR-6, FR-12, FR-13, FR-14, FR-16, US-2, US-3, US-4, US-6, NFR-1 | UNIT-3, UNIT-4 |
| UNIT-6 | `Discovery` com JmDNS (desktop) e NsdManager (Android), IP manual | FR-11, US-5 | UNIT-2 |
| UNIT-7 | Telas Dispositivos, Parear, Conflito e aviso na Hoje, com portão visual | FR-19, NFR-8 | UNIT-5, UNIT-6 |
| UNIT-8 | Dois processos desktop convergindo, `reopen.ts` estendido, emenda da M-9, README, CI | FR-20, NFR-7 | UNIT-7 |

**Cobertura.** Todo FR (1 a 20) e toda US (1 a 8) tem um único dono. Nenhum ciclo no DAG.

## 2.8 Contract Design

### Protocolo (versão 1, HTTPS com TLS 1.3, JSON salvo onde dito)

Os dois lados são servidor e cliente. Toda conexão confere a impressão digital (SHA-256 do certificado) do outro lado; o servidor pede certificado do cliente e só aceita os pareados, exceto em `POST /v1/pair`.

| Rota | Corpo da resposta | Quem pode |
|---|---|---|
| `POST /v1/pair` com `{secret, deviceId, name, certFingerprint}` | `{deviceId, name}` | qualquer um, uma vez, com o segredo vigente (2 min, 5 tentativas) |
| `GET /v1/hello` | `{protocol, deviceId, name, appVersion}` | pareados |
| `GET /v1/workspaces` | `[{syncId, name, schemaRevision, vector}]` só dos workspaces ligados para quem pergunta | pareados |
| `POST /v1/workspaces/{syncId}/snapshots` | manifesto `{snapshotId, syncId, name, schemaRevision, vector, dbSize, dbSha256, files:[{hash, ext, size}]}` | pareados, workspace ligado |
| `GET /v1/snapshots/{snapshotId}` | bytes do banco (`application/octet-stream`) | pareados |
| `GET /v1/workspaces/{syncId}/files/{hash}` | bytes do arquivo | pareados, workspace ligado |
| `POST /v1/workspaces/{syncId}/pull-request` com `{vector}` | `202`; o receptor puxa se o vetor recebido for mais novo | pareados, workspace ligado |

O vetor é um objeto `{"<deviceId>": contador}`. Erros: `{code, message}` com `PROTOCOL_VERSION`, `NOT_PAIRED`, `SYNC_OFF`, `PAIR_REFUSED`, `SCHEMA_NEWER`, `WRITER_ACTIVE`, `SNAPSHOT_GONE`, `HASH_MISMATCH`, `FOLDER_NOT_CLAIMED`.

### Pareamento (revisado em 2026-11-29)

Pedido do autor: o código de pareamento tem que poder ser digitado. O aparelho que já está configurado mostra um código de 12 caracteres (`K7QD-M2PX-9WTF`, 60 bits, alfabeto sem `0 O 1 I`), o endereço onde escuta e um QR code com o mesmo contato mais a impressão digital do certificado. O aparelho novo digita o código e o endereço (ou escolhe o aparelho na lista dos encontrados por mDNS), ou lê o QR.

O segredo nunca vai pela rede. Cada lado manda uma prova `HMAC-SHA256(segredo, "mind-pair-v1|<papel>|<impressão do servidor>|<impressão do cliente>")` amarrada aos dois certificados da própria conexão, e confere a prova do outro. Quem está no meio e mostra um certificado seu a cada lado não consegue produzir nenhuma das duas provas sem o segredo, e o segredo de 60 bits vale 2 minutos e 5 tentativas. Na conexão com código digitado o aparelho novo ainda não conhece a impressão digital: ele a aprende no handshake e a guarda só depois de conferir a prova do servidor. Detalhes e vetores em `docs/sync-protocol.md` § 4 e `fixtures/sync/vectors.json` (`pairingProofs`).

O servidor tenta sempre a porta 47653 e só usa outra se ela estiver ocupada, para o endereço digitado continuar valendo depois de reiniciar o app. Se a rede muda o IP do aparelho, a descoberta por mDNS o reencontra; sem mDNS, o campo de endereço manual na tela Dispositivos resolve.

### Portas Kotlin (core)

| Porta | Operações |
|---|---|
| `PeerClient` | `hello`, `pair`, `workspaces`, `createSnapshot`, `download`, `file`, `requestPull` |
| `SyncServer` | `start(handlers): port`, `stop` (só abre porta quando chamado) |
| `SnapshotStore` | `syncIdOf`, `vectorOf`, `create(syncId)`, `apply(syncId, snapshot, manifest)`, `missingFiles`, `readFile` |
| `SyncState` | dispositivo, pareados, ligações, conflitos pendentes, última troca |
| `Identity` | `deviceId`, `fingerprint`, material TLS |
| `Discovery` | `announce(port)`, `stopAnnounce`, `find(): Flow<PeerAddress>` |
| `SyncApi` (para a UI) | `status`, `setEnabled`, `offerPairing`, `pair`, `forget`, `link(syncId, deviceId, on)`, `syncNow`, `conflicts`, `resolve(syncId, KeepLocal|KeepRemote)` |

### Fluxos

```mermaid
sequenceDiagram
  participant A as Aparelho A (servidor da oferta)
  participant B as Aparelho B
  A->>A: gera segredo, mostra QR e texto
  B->>A: POST /v1/pair (TLS fixado pela oferta)
  A-->>B: deviceId e nome; A grava B como pareado
  B->>B: grava A como pareado

  Note over A,B: Sincronizar agora (B puxa)
  B->>A: GET /v1/workspaces
  A-->>B: syncId, vetor
  B->>B: compara vetores
  alt remoto mais novo
    B->>A: POST /snapshots
    A-->>B: manifesto
    B->>A: GET /snapshots/id e arquivos ausentes
    B->>B: verifica, copia de seguranca, aplica atomico
  else local mais novo
    B->>A: POST /pull-request com vetor
    A->>B: A passa a puxar de B
  else conflito
    B->>B: marca conflito pendente (nada aplicado)
  end
```

### Decisão local antes de aplicar

`RemoteNewer`: aplicar. `LocalNewer`: pedir que o outro puxe. `Equal`: nada. `Conflict`: gravar pendência e avisar; `resolve(KeepRemote)` baixa e aplica (com cópia de segurança), `resolve(KeepLocal)` guarda o vetor máximo e pede que o outro puxe, depois de uma cópia de segurança do que o outro lado tinha ser feita por ele ao aplicar.
