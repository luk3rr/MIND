# Modelo de dados

Status: draft · Confiança: média · Fonte: `data/migrations/`

Pasta de dados: `~/.config/mind` (Linux) ou `%APPDATA%\mind` (Windows), `MIND_DATA_DIR` sobrepõe; no Android, `files/mind`. [src: desktopApp/.../Main.kt]

```mermaid
erDiagram
  workspace ||--|| workspace_db : "pasta propria"
  material ||--o{ chunk : tem
  material ||--o{ generation_run : origina
  generation_run ||--o{ item : produz
  topic ||--o{ item : rotula
  item ||--o| card_state : agenda
  item ||--o{ review_log : historico
  item ||--o{ attempt : respostas
```

- `app.db`: `workspace`, `setting`, `consent`, `cost_ledger`, `model_price`.
- `workspace.db`: `material`, `chunk`, `chunk_fts` (FTS5), `generation_run`, `item`, `topic`, `card_state`, `review_log`, `attempt`, `pretest_attempt`, `study_session`, `image`, `job`, `chat_message`, `meta`, `chunk_embedding` (criada pela versão anterior; a busca semântica não existe no app atual). [mem: M-30]
- `planning.db` (planejamento de estudos, um por pasta de dados, criado na primeira gravação): `subject`, `lane`, `task`, `marker`, `task_marker`, `task_tag`, `queue`, `change`, `writer`. Preparado para sincronização por linha, sem troca ainda (BL-42): chave `uid` em texto (linha de par derivada das duas pontas), ordem por `rank` em texto, apagado por `deleted_at` (gatilhos recusam `DELETE`) e registro de mudanças em `change`, preenchido por gatilhos. Só a linha pedida é marcada; o que depende dela é resolvido na leitura. O ligar a um workspace guarda `sync.workspace_id`. [src: data/migrations/planning, core/.../planning]
- Fora dos bancos: arquivos originais e imagens na pasta do workspace; chave do provedor cifrada em `ai/`; estado e identidade da sincronização em `sync/`. Nada disso de chave, consentimento ou configurações do aparelho sincroniza. [mem: M-38, M-25]
- Migrações aplicadas ficam em `_migrations`; um banco com um id desconhecido é recusado, não alterado. [src: data/.../MigrationRunner.kt]
