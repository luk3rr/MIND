# Tarefas — planning-backup

## Comando de verificação

```
make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest
```

No fim (3.6) roda também `make check` e o CI da `main`. Todo teste usa pastas temporárias com dados fictícios e as
apaga (M-21, M-43).

## Bolts

| Bolt | Units | Pronto quando |
|---|---|---|
| B-1 | UNIT-1 | Um planejamento fictício sai num `.zip` pela tela, e converter um banco antigo guarda a cópia antes |
| B-2 | UNIT-2 | O arquivo exportado entra em outra pasta e aparece igual; recusas e falhas não mudam nada; `make check` e CI verdes |

Cada unit termina com o comando de verificação verde, commit explicado e CI verde antes do push seguinte.

## UNIT-1 — exportar e cópia antes de converter (esqueleto)

- [x] T-1.1 `core`: porta das cópias do planejamento, manifesto, nome sugerido e exportação sob a trava — FR-1; testes: conteúdo do `.zip`, somente leitura, sem planejamento
- [x] T-1.2 `data`: escrita do `.zip` e de cópias em `planning-backups/` — FR-1, FR-6
- [x] T-1.3 Cópia antes de converter o `planning.db` — FR-6; testes: cópia no formato antigo, falha da cópia não converte
- [x] T-1.4 `ui`: menu "Mais" no Ciclo, Exportar backup e aviso — FR-10; testes de tela

Resultado (2026-12-05): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes e o APK de
depuração compila; 6 testes novos em `PlanningBackupTest` e 5 em `PlanBackupScreensTest`. Arquivos:
`core/.../PlanningBackupApi`, `planning/PlanningCopies`, `PlanningArchiver`, `PlanningBackup`, `PlanningDatabase`,
`PlanningSession`, `data/.../JvmPlanningCopies`, `ui/.../PlanBackupActions`, `PlanBackupParts`, `CicloScreen`. Sem
desvios.

## UNIT-2 — importar

- [x] T-2.1 `core` e `data`: examinar o arquivo, converter a cópia, contagens, recusas — FR-2, FR-7, FR-8, FR-12; testes: cada recusa, formato antigo, identidade nova
- [x] T-2.2 Substituir com cópia, poda e planejamento ilegível — FR-3, FR-4, FR-5, FR-9, NFR-1; testes: ida e volta entre duas pastas, falha em cada passo
- [x] T-2.3 `ui`: diálogo de confirmação, avisos, importar no vazio e na falha, estado limpo depois — FR-2, FR-10, FR-11, NFR-3; testes de tela, janela estreita, capturas nos dois temas
- [x] T-2.4 `docs/development.md`, codekb e backlog — FR-4; conferência final, `make check` e CI

Resultado (2026-12-05): `make quality` sem achados, testes de `:core`, `:data` e `:ui` no desktop verdes e
`make check` verde. 12 testes novos em `PlanningImportTest`, `PlanBackupScreensTest` com 10, e capturas por
`PlanBackupScreenshots` conferidas no tema escuro largo e no claro estreito. Arquivos: `core/.../planning/BackupArchive`,
`PlanningImporter`, `PlanningImportModel`, `PlanningCopies`, `PlanningSession`, `backup/BackupPorts`,
`data/.../JvmPlanningCopies`, `DatabaseCopy`, `ui/.../PlanBackupActions`, `PlanBackupParts`, `PlanChrome`,
`CicloScreen`, `PlanningModel`, `BackupPicker.desktop`, `docs/development.md` e a codekb. Sem desvios dos requisitos.
