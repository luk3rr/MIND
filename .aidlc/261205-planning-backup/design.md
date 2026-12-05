# Desenho — planning-backup

## 1.6 Rough mockups

Arquivo: `mockups/planning-backup.html` (autocontido, dados fictícios, temas escuro e claro, janela estreita).

```mermaid
flowchart LR
  C[Ciclo] -->|Mais| M[Menu]
  M -->|Exportar backup| S[Salvar arquivo] --> OK[Aviso: salvo]
  M -->|Importar backup| A[Escolher arquivo]
  V[Vazio ou falha] -->|Importar backup| A
  A -->|serve| D[Confirmar importação] -->|Substituir| N[Planejamento novo e aviso da cópia]
  A -->|não serve| R[Motivo da recusa]
```

## 2.5 Refined mockups

| Tela ou estado | O que mostra | Requisitos |
|---|---|---|
| Menu aberto | "Mais" com Exportar backup e Importar backup | FR-10 |
| Exportado | Aviso de backup salvo | FR-1 |
| Confirmar importação | Arquivo, data e tabela "aqui" contra "no arquivo"; Substituir em `danger` | FR-2, FR-3 |
| Importado | Planejamento novo e o caminho da cópia do anterior | FR-4, FR-11 |
| Vazio, Confirmar no vazio | Importar direto do aviso; sem nada a substituir | FR-10, FR-2 |
| Arquivo recusado | Motivo, nada mudado | FR-7 |
| Gravando, Carregando | Ações esperando | FR-10 |
| Erro ao abrir | Tentar de novo e Importar backup | FR-9 |
| Somente leitura | Exportar ligado, Importar desligado | FR-1, FR-10 |

Não há estado "sem provedor": nada aqui usa modelo.

## 2.1 Codebase analysis

Base: `.aidlc/codekb/MIND/` e o código em `647dd14`.

| Área | Como é hoje | Efeito nesta intent | Onde |
|---|---|---|---|
| Backup | `.zip` por workspace: manifesto, `VACUUM INTO` do banco e arquivos; a importação cria um workspace novo | Mesmos `ByteSink`, `ByteSource`, leitura do `.zip` e seletores de arquivo (PC e Android) | `core/backup`, `data/JvmWorkspaceArchives` |
| Planejamento | Um `planning.db`, aberto por `PlanningSession` sob uma trava; criado na primeira gravação | Exportar e trocar o banco passam pela mesma trava | `core/planning` |
| Conversão | O workspace guarda cópia em `format-backups/`; o `planning.db` converte sem cópia | FR-6 | `PlanningDatabase.store` |
| Vínculo | O assunto guarda o `sync.workspace_id`, que vai dentro do backup do workspace | Importados os dois, o atalho volta sozinho | `PlanningDevice` |
| Telas | Título do Ciclo, avisos de vazio e falha; `ActionMenu` | FR-10 | `ui/app/CicloScreen`, `PlanChrome` |

## 2.6 Domain design

```mermaid
flowchart LR
  UI[Ciclo e diálogo] --> API[PlanningBackupApi]
  API --> SVC["core: PlanningBackup (regras e trava)"]
  SVC --> PORT[PlanningCopies]
  PORT --> DB[("planning.db")]
  PORT --> ZIP[".zip escolhido"]
  PORT --> OLD["planning-backups/"]
  PORT --> CAND["planning-import/ (cópia em exame)"]
```

### O arquivo

`.zip` com exatamente `manifest.json` (`format: mind-planning`, `format_version: 1`, `app_version`,
`schema_revision`, `exported_at`) e `planning.db`.

### ADRs

| ADR | Decisão | Motivo e consequência |
|---|---|---|
| ADR-1 | Formato próprio (`mind-planning`), distinto do de workspace | Um não é aceito no lugar do outro, com motivo claro |
| ADR-2 | Importar tem dois passos: examinar (copia para `planning-import/`, confere integridade, converte, lê e conta) e confirmar | A confirmação mostra o que o arquivo tem; nada muda antes dela; o que sobrar de um exame é apagado no seguinte ou ao cancelar |
| ADR-3 | A troca é um renome do banco examinado sobre o `planning.db`; antes, o atual é consolidado num arquivo só (checkpoint) | Interrompido, fica um banco inteiro (NFR-1). Não se reescreve linha por linha, o que os gatilhos recusariam |
| ADR-4 | Antes da troca: banco íntegro vira `.zip` em `planning-backups/` (nome escrito só quando inteiro); banco que não passa na conferência é copiado como está | FR-4, FR-9. Falhou a cópia, nada é trocado |
| ADR-5 | A poda das cópias olha só os nomes terminados em `-before-import.zip` | A-1: as de conversão e as ilegíveis ficam |
| ADR-6 | O banco examinado recebe um `writer.device` novo | FR-12; para o BL-42, a cópia importada não se passa pelo aparelho de origem |
| ADR-7 | A cópia antes de converter é feita por `PlanningDatabase`, no mesmo formato exportável | FR-6; importá-la a converte de novo |

### Regras da importação

```mermaid
sequenceDiagram
  participant P as Pessoa
  participant S as PlanningBackup
  P->>S: escolhe o arquivo
  S->>S: confere zip, manifesto, membros e banco; converte a cópia
  S-->>P: contagens do arquivo e do atual (ou o motivo da recusa)
  P->>S: Substituir
  S->>S: guarda o atual em planning-backups/
  S->>S: troca o banco e poda as cópias
  S-->>P: planejamento novo e caminho da cópia
```

### Assumptions & open questions

- Nenhuma além das de requirements.md.

### Como ficou

- A importação é um caso de uso próprio (`PlanningImporter`), ao lado do de exportar; as regras do arquivo ficam em
  `BackupArchive`.
- `ByteSource` passou a dizer o nome do arquivo onde o aparelho o informa (PC), para o diálogo.
- Um arquivo de backup de workspace é recusado dizendo onde importá-lo.

## 2.7 Units of work

```mermaid
flowchart LR
  U1["UNIT-1 exportar e cópia antes de converter"] --> U2["UNIT-2 importar"]
```

| Unit | Entrega que a pessoa vê | Requisitos | ADRs |
|---|---|---|---|
| UNIT-1 (esqueleto) | Menu "Mais" no Ciclo com Exportar backup; cópia antes de converter | FR-1, FR-6, FR-10 (exportar) | 1, 7 |
| UNIT-2 | Importar com exame, confirmação, substituição, cópias e recusas; avisos de vazio e falha | FR-2 a FR-5, FR-7 a FR-12; NFR-1, NFR-3 | 2 a 6 |

### Assumptions & open questions

- Nenhuma.
