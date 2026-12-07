# Modelo de dados

Status: draft · Confiança: média · Fonte: `data/migrations/`

Pasta de dados: `~/.config/mind` (Linux) ou `%APPDATA%\mind` (Windows), `MIND_DATA_DIR` sobrepõe; no Android, `files/mind`. [src: desktopApp/.../Main.kt]

```mermaid
erDiagram
  workspace ||--|| workspace_db : "pasta propria"
  material ||--o{ chunk : tem
  material_folder ||--o{ material : agrupa
  material ||--o{ material_tag : etiqueta
  material ||--o{ generation_run : origina
  generation_run ||--o{ item : produz
  topic ||--o{ item : rotula
  item ||--o| card_state : agenda
  item ||--o{ review_log : historico
  item ||--o{ attempt : respostas
```

- `app.db`: `workspace`, `setting`, `consent`, `cost_ledger`, `model_price`.
- `workspace.db`: `material`, `material_folder`, `material_tag`, `chunk`, `chunk_fts` (FTS5), `generation_run`, `item`, `topic`, `card_state`, `review_log`, `attempt`, `pretest_attempt`, `study_session`, `image`, `job`, `chat_message`, `meta`, `chunk_embedding` (criada pela versão anterior; a busca semântica não existe no app atual). [mem: M-30]
- `workspace.db`, formato por linha, trocado entre aparelhos (BL-42): toda linha sincronizável tem `uid` (a antiga, derivada do próprio conteúdo imutável; a nova, aleatória); gatilhos registram cada mudança em `change`, com aparelho e hora tirados de `writer`; apagar é marcar `deleted_at` (gatilhos recusam `DELETE`) e as leituras passam pelas visões `live_*`, que escondem o marcado e esvaziam o vínculo para ele; a aprovação e o descarte na revisão ficam no item (`review_approval`, `review_discarded`) e `live_generation_run` soma essas contagens ao resíduo guardado na geração; `review_log.device` diz quem fez a revisão, e "Desfazer" só vale para as deste aparelho. Só os ajustes de estudo, as opções da prática, a meta de tempo e a última página lida viajam. Antes de converter, o app guarda uma cópia em `format-backups/`. A troca usa `sync_log` (identidade do registro, renovada quando o aparelho que escreve muda e apagada no banco tirado de um backup), `sync_peer` (posição lida e confirmada por par) e `sync_discarded` (versões que perderam); o texto de material e conversa apagados é esvaziado depois que todo par ligado viu o apagamento. [src: data/migrations/workspace/0009 a 0011, data/.../DatabaseCopy.kt, Tombstones.kt]
- Pastas e tags dos materiais (intent 261206-material-folders-tags, migração `0013`): `material.folder_id` (vazio = sem pasta, lido como vazio também quando a pasta está apagada), `material_folder` (clone do `topic`: nome único entre as vivas sem diferenciar maiúsculas, apagada por `deleted_at`, juntada por `merged_into`; a junção é o mesmo código dos tópicos, `NameJoins`) e `material_tag` (uma linha por material e tag, `uid` = uid do material, `:` e a tag em minúsculas; tirar marca `deleted_at` e pôr de novo limpa; sem "apagado vence"). Leituras pelas visões `live_material_folder` e `live_material_tag`. [src: data/migrations/workspace/0013_material_folders_tags.sql]
- `planning.db` (planejamento de estudos, um por pasta de dados, criado na primeira gravação): `subject`, `lane`, `task`, `marker`, `task_marker`, `task_tag`, `queue`, `change`, `writer`, e `sync_log`, `sync_peer`, `sync_discarded` como no workspace. Trocado linha a linha com todo aparelho pareado (BL-42): chave `uid` em texto (linha de par derivada das duas pontas), ordem por `rank` em texto, apagado por `deleted_at` (gatilhos recusam `DELETE`) e registro de mudanças em `change`, preenchido por gatilhos. Só a linha pedida é marcada; o que depende dela é resolvido na leitura. O ligar a um workspace guarda `sync.workspace_id`. Tem backup próprio (`.zip`, formato `mind-planning`): importar examina uma cópia em `planning-import/`, troca o banco por um renome e guarda o anterior em `planning-backups/` (5 cópias de importação; as de antes de converter e as de banco ilegível ficam); o banco importado escreve sob um `writer.device` novo e esquece a identidade do registro (compara tudo de novo com cada par). [src: data/migrations/planning, core/.../planning, data/.../JvmPlanningCopies.kt]
- `collections.db` (coleções de workspaces, um por pasta de dados, criado na primeira gravação; intent 261206-study-sets): `collection(uid, name, created_at, deleted_at)`, `collection_workspace(uid = coleção:workspace, collection_uid, workspace_uid, created_at, deleted_at)`, `change`, `writer`, com gatilhos como os do planejamento (`DELETE` recusado). `workspace_uid` é o `sync.workspace_id` do workspace, nunca o número local (o `identify` dá o uuid se faltar). Nome único entre as vivas, sem diferenciar maiúsculas, garantido só pelo serviço (sem índice no banco, para a futura troca nunca falhar por ele). Local por ora: sem tabelas `sync_*`; as regras de cada coluna ficam prontas em `COLLECTIONS_RULES` (BL-42 soma `sync_*`, protocolo e junção de coleções de mesmo nome). Fora do snapshot de workspace. Backup próprio (`.zip`, formato `mind-collections`): importar examina em `collections-import/`, guarda as atuais em `collections-backups/` (5 cópias) e troca por renome. [src: data/migrations/collections, core/.../collections, data/.../JvmCollectionCopies.kt]
- `acervo.db` (catálogo de livros, um por pasta de dados, criado na primeira gravação; intent 261207-book-library): `book(uid, title, rel_path, format, size, content_hash, …, deleted_at)` e `book_state(uid, page, zoom, continuous, opened_at, …)` viajam (uid, `deleted_at`, gatilho que recusa `DELETE`, `change` e `writer`, sem chave estrangeira, como o `collections.db`); `book_file` é local do aparelho (tamanho, data, situação `new/ok/missing/locked/broken`, páginas, nome da capa, de onde veio o título, visto em), sem gatilhos. A pasta dos livros **nunca** vai para o banco: é preferência do aparelho (`acervo.folder`), e o livro guarda o caminho relativo com `/`. A identidade do livro é o uid; o hash (SHA-256) só detecta mudança e reconhece arquivo movido. Banco de versão mais nova é recusado; mais antigo só migra quando gravável, depois de uma cópia em `sync-backups/`. Sem backup próprio nesta fase (BL-62). Capas ficam em `<pasta de dados>/cache/acervo` (gravação atômica; descartáveis). [src: data/migrations/acervo, core/.../acervo, data/.../DesktopBookFiles.kt]
- Fora dos bancos: arquivos originais e imagens na pasta do workspace; chave do provedor cifrada em `ai/`; estado e identidade da sincronização em `sync/`. Nada disso de chave, consentimento ou configurações do aparelho sincroniza. [mem: M-38, M-25]
- Migrações aplicadas ficam em `_migrations`; um banco com um id desconhecido é recusado, não alterado. [src: data/.../MigrationRunner.kt]

## Cache do OCR de seleção

Para selecionar texto de páginas escaneadas, as palavras reconhecidas (texto e caixa em pontos da página) ficam em
`<pasta de dados>/cache/ocr/<sha256 de caminho, tamanho e data>/<página>.json`. Não faz parte dos dados da pessoa: não
migra, não sincroniza e pode ser apagado a qualquer hora (a página é lida de novo). Pastas somente leitura nunca
rodam OCR nem gravam o cache. Um arquivo danificado equivale a nenhum arquivo.
