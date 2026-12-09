# Desenho — sync-files

## 1.6 Rough mockups / 2.5 Refined mockups

Arquivo: `mockups/sync-files.html` (autocontido, dados fictícios, temas escuro e claro, janela estreita, 8 telas e
estados). Aprovado em 1.6 (2026-12-08); o 2.5 é o mesmo arquivo, sem mudança pedida pelo desenho.

| Tela ou estado | O que mostra | Requisitos |
|---|---|---|
| Dispositivos: baixando, em dia, sem espaço, pausada | Painel "Arquivos dos materiais": estado, arquivo atual com aparelho e bytes, total da fila, próximos | FR-11 |
| Biblioteca: estados, acima do limite | Coluna "Original" com o estado por material, "Baixar neste aparelho", "Tentar de novo"; Ler desligado sem original | FR-6, FR-12 |
| Abrir sem original | Aviso "O PDF ainda está chegando", com progresso, e o material à frente na fila | FR-3, FR-12 |
| Download falhou | Motivo (hash diferente, nenhum aparelho com o arquivo) | FR-4, FR-7 |

## 2.1 Codebase analysis

Base: `.aidlc/codekb/MIND/` e o código de `7d6a8b1` (ver 2.1 em `requirements.md`).

| Área | Como é hoje | O que muda | Onde |
|---|---|---|---|
| Linha do material | `stored_path` viaja; nenhum hash | `file_sha256`, `file_size` (viajam); tabela local `original_local` (não viaja) | `data/migrations/workspace/0014_*.sql`, `EntityRules.kt` |
| Importação | Grava o arquivo e a linha | Grava também hash e tamanho (os bytes já estão na memória) | `MaterialImportService.kt`, `SqlMaterialImportWriter.kt` |
| Rota de arquivo | `GET .../files/{hash}`, só imagens, inteiro | Aceita `?from=`, serve também originais, `FILE_MISSING` | `SyncRoutes.kt`, `TlsPeerClient.kt`, `SyncHost.kt`, `FileSnapshotStore.kt` |
| Fila de arquivos | Não existe | `FileTransfers` (núcleo, genérica) e `OriginalStore` (dados) | `core/.../sync/FileTransfers.kt`, `data/.../FileOriginalStore.kt` |
| Exclusão vinda do par | Só marca a linha | A varredura depois da troca apaga a pasta do original | `OriginalStore.reconcile` |
| Telas | Dispositivos sem arquivos; Biblioteca sem estado do original | Painel e coluna novos; aviso ao Ler | `DispositivosScreen.kt`, `MaterialsTable.kt`, `BibliotecaModel.kt` |

## 2.6 Domain design

```mermaid
flowchart LR
  EX[Troca de dados do workspace] -->|terminou| SC[OriginalStore.reconcile]
  ST[Ligar a sync] --> SC
  SC -->|apaga pastas de materiais apagados| FS[(pasta do workspace)]
  SC -->|faltando ou hash diferente| FT[FileTransfers: fila]
  UI[Biblioteca: Ler / Baixar] -->|prioridade, sob demanda| FT
  FT -->|espaco e limite| POL{cabe?}
  POL -->|nao| ST2[sem espaco / acima do limite]
  POL -->|sim| GET["GET files/{hash}?from=N"]
  GET -->|de quem tem: par da troca, depois outros| PART[".part na pasta de chegada"]
  PART -->|SHA-256 confere| MV[rename atomico para stored_path]
  PART -->|nao confere| FAIL[descarta, falhou]
  FT --> STAT[SyncApi.files: estado] --> SCR[Dispositivos e Biblioteca]
```

### ADRs

| ADR | Decisão | Motivo e consequência |
|---|---|---|
| ADR-1 | Migração `workspace/0014`: `material.file_sha256` (texto) e `material.file_size` (inteiro), no gatilho de mudança e nas regras da linha (texto e inteiro, como os outros). Uma tabela local `original_local(stored_path, sha256, size, modified_ms)` guarda o hash já calculado de cada arquivo deste aparelho e não entra nas regras | FR-1, FR-9, NFR-2. O hash viaja e o receptor confere; o cache local evita reler os PDFs a cada abertura: só se recalcula quando tamanho ou data do arquivo mudam |
| ADR-2 | O hash dos materiais existentes é calculado em segundo plano pela mesma varredura (ADR-4), no aparelho que tem o arquivo, e gravado pela porta de escrita comum (vira mudança e viaja). Quem não tem o arquivo deixa nulo e recebe do outro | FR-1. Dois aparelhos com o mesmo arquivo gravam o mesmo valor; o desempate de sempre escolhe uma linha, com conteúdo igual |
| ADR-3 | O protocolo passa a 5. `GET /v1/workspaces/{syncId}/files/{hash}?from=N` serve, pelo hash, uma imagem ou o original de um material vivo, a partir do byte `N` (padrão 0), com `Content-Length` do que falta; sem o arquivo, `404 FILE_MISSING`; `from` além do tamanho, `400`. O cliente ganha `file(syncId, hash, from, sink)` | FR-4, FR-7, FR-13. Uma rota só, com retomada; sem `Range` do HTTP, que o transporte próprio não tem |
| ADR-4 | `OriginalStore` (porta do núcleo, implementada em `data` com `java.io.File`): `reconcile(workspace)` lista os materiais vivos com hash cujo arquivo falta, tem outro tamanho ou outro hash (pelo cache), apaga a pasta dos materiais apagados que ainda tem arquivo, e completa os hashes que faltam; `partOf(hash)`, `append`, `finish` (confere SHA-256 e renomeia de uma vez para `stored_path`, substituindo o antigo) e `discard`; `free()` | FR-2, FR-4, FR-8, FR-9. Uma varredura que compara o banco com a pasta também se recupera de queda do app no meio |
| ADR-5 | `FileTransfers` (núcleo, genérico): trabalhos `{key, label, hash, size, manual, sources, target}`; um por vez; antes de cada um, a política (tamanho ≤ 200 MB ou manual; livre − o que falta ≥ 1 GB); fontes em ordem (par da troca, depois os pareados vistos); retoma do tamanho do `.part`; publica `FilesStatus` (atual, fila, totais, estado por chave). O alvo (`target`) é uma interface; o original do material é um alvo, um livro do Acervo será outro | FR-3, FR-5 a FR-7, FR-14. A mesma fila serve ao Acervo trocando só a fonte e o alvo |
| ADR-6 | `.part` em `files/.incoming/<hash>.part` dentro do workspace (mesmo disco, para o rename ser atômico); o nome é o hash, então a retomada vale com qualquer fonte. `reconcile` apaga `.part` sem trabalho correspondente | FR-4, D-8 |
| ADR-7 | `stored_path` que chega é aceito só se casar `^files/[A-Za-z0-9_-]{1,64}/[^/\\]{1,255}$`, sem `..` e fora de `files/images` e `files/.incoming`; a exclusão usa a mesma regra | FR-8, FR-15, M-38 |
| ADR-8 | `SyncEngine` chama `reconcile` e enfileira depois de cada `syncNow` (para os workspaces que trocaram) e ao ligar; os trabalhos rodam num job próprio do escopo da sync, fora do `gate` da troca; Pausar, desligar e esquecer cancelam o job atual (o `.part` fica) ou tiram a fonte | FR-2, FR-3, FR-10 |
| ADR-9 | `SyncApi` ganha `files: StateFlow<FilesStatus>`, `fetchOriginal(workspaceId, materialId)` (sob demanda ou prioridade) e `retryOriginal`. A Biblioteca lê o estado por `(workspaceId, materialId)`; o leitor que recebe `FILE_MISSING` prioriza e mostra o aviso | FR-11, FR-12 |
| ADR-10 | O estado dos trabalhos vive só na memória (A-5); ao reabrir, `reconcile` refaz a fila a partir do banco, dos arquivos e dos `.part` | A-5 |

### Fluxo de um original

```mermaid
sequenceDiagram
  participant T as Tablet
  participant P as PC
  T->>P: troca de dados (protocolo 5)
  T->>T: reconcile: material M sem arquivo (hash h, 32 MB)
  T->>P: GET files/h?from=0
  P-->>T: bytes 0..18 MB (conexao cai)
  T->>P: GET files/h?from=18874368
  P-->>T: bytes restantes
  T->>T: SHA-256 = h, rename para files/u/m.pdf, estado "neste aparelho"
```

### Assumptions & open questions

- ASSUMPTION A-7: a pasta `files/.incoming/` e a tabela `original_local` não entram em backups de workspace como dado
  útil; um backup importado refaz o cache. [ADR-1, ADR-6]

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 hash na linha"] --> U2["UNIT-2 transferencia com retomada"] --> U3["UNIT-3 originais na troca"] --> U4["UNIT-4 telas"] --> U5["UNIT-5 prova no AVD e fechamento"]
```

| Unit | Entrega | Requisitos | ADRs |
|---|---|---|---|
| UNIT-1 | Migração 0014, regras, hash na importação, cache local, preenchimento dos existentes; comparação de leituras (M-44) | FR-1; NFR-2, NFR-5 | 1, 2 |
| UNIT-2 (esqueleto) | Protocolo 5, rota com `from` e `FILE_MISSING`, `FileTransfers` com política, fontes, retomada e hash, alvo `.part`; contrato e vetores | FR-4 a FR-7, FR-13, FR-14, FR-15; NFR-3, NFR-4 | 3, 5, 6, 7 |
| UNIT-3 | `reconcile` depois da troca e ao ligar; exclusão apaga o original; hash novo substitui; pausa, desligar, esquecer; `SyncApi.files`; dois e três aparelhos com bancos reais; dois processos com 200 MB | FR-2, FR-3, FR-8 a FR-10; NFR-1, NFR-3 | 4, 8, 9, 10 |
| UNIT-4 | Painel em Dispositivos, coluna e botões na Biblioteca, aviso ao Ler; testes de interface e capturas nos dois temas | FR-11, FR-12; NFR-7 | 9 |
| UNIT-5 | Prova no AVD `tablet` (PC para emulador, abrir o PDF), `make check`, codekb, BL-42 e backlog, proposta de release | NFR-7; SM-1 a SM-5 | todos |
