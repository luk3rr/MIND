# Tasks — board-card-drag

Verification command: `make quality && ./gradlew :ui:desktopTest`; prova no app empacotado do desktop (dois temas) e no
emulador Android; `make check` no fim. Testes novos falham sem a mudança. Commit, push e merge só com autorização.

## 2.9 Delivery plan
BOLT-1, uma unidade só.

## Tasks
### UNIT-1 — arrastar no quadro   Status: verified (2026-12-23)
- [x] T-1.1 Gestos, card seguindo o ponteiro, espaço e gravação da posição (FR-1 a FR-5, FR-7)
- [x] T-1.2 Rolagem automática (FR-6)
- [x] T-1.3 Testes em `BoardScreensTest`
- [x] T-1.4 Guia de estilo, provas no app e `make check`
