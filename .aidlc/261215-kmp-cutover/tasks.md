# Tarefas — kmp-cutover

- [x] T-1.1 pasta de dados, textos e nome do pacote (FR-1) — testes da interface e `dpkg-deb -I`
- [x] T-1.2 cópia compactada dos dados e conferência numa cópia restaurada (FR-1) — contagens iguais às do SQLite
- [x] T-2.1 migrações em `kmp/data/migrations`, remoção do Electron, Makefile, hooks, CI e release (FR-2) — verificação completa e clone limpo
- [x] T-2.2 documentação (FR-2)
- [x] T-3.1 Estudar: filtro, mistura, estudo antecipado, limite diário, Ctrl+Z e ajustes (FR-3) — `StudyQueueTest`
- [x] T-3.2 Hoje: cronômetro, tópicos fracos, questões a praticar e pasta vazia (FR-3) — `TodayScreenTest`
- [x] T-3.3 Biblioteca, cronômetro nas outras telas e informações menores (FR-3) — `ShellExtrasTest`
- [x] T-4.1 atualização de bancos antigos (FR-4) — `FreshFolderTest`

Verificação: `make check`, mais `:data:testAndroidHostTest`.
