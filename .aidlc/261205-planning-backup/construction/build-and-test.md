# 3.6 Build and test — planning-backup (BL-43)

## Verificação

Código de `3ef0c37`.

| Comando | Resultado |
|---|---|
| `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` | verde (cabeçalhos, estilo, formatação, detekt e compilador sem achados) |
| `make check` | BUILD SUCCESSFUL, 2026-12-05 |
| CI da `main` | verde em `181dace` (UNIT-1, execução 47522387458) e `3ef0c37` (UNIT-2, execução 47523430482): Linux, Windows e Android |

## Requisito → prova

| Requisito | Prova |
|---|---|
| FR-1 | `PlanningBackupTest`: manifesto e cópia inteira; pasta só de leitura exporta; sem planejamento nada se exporta. `PlanBackupScreensTest`: o arquivo vai para onde a pessoa diz |
| FR-2, FR-3 | `PlanningImportTest`: contagens do arquivo e do atual; desistir não muda nada. `PlanBackupScreensTest`: comparação e substituição |
| FR-4 | `PlanningImportTest`: a cópia importa de volta; sem cópia nada é trocado |
| FR-5 | `PlanningImportTest`: sete importações deixam cinco cópias e os outros arquivos |
| FR-6 | `PlanningBackupTest`: planejamento antigo guardado antes de converter; sem a cópia nada é convertido |
| FR-7 | `PlanningImportTest`: dez arquivos que não servem, cada um com o motivo, sem mudar nada |
| FR-8 | `PlanningImportTest`: backup de formato anterior convertido, arquivo intacto |
| FR-9 | `PlanningImportTest`: banco ilegível copiado como está e substituído. `PlanBackupScreensTest`: importar a partir da falha |
| FR-10, FR-11 | `PlanBackupScreensTest`: menu, vazio, falha, recusa; depois de importar não há desfazer do anterior |
| FR-12 | `PlanningImportTest`: identificador de escrita novo, registro de mudanças conservado, mudança seguinte sob o novo |
| SM-1 | `PlanningImportTest`: o retrato exportado numa pasta é igual ao importado em outra; o vínculo com o workspace volta quando o backup dele é importado |
| NFR-1 | `PlanningImportTest`: troca interrompida antes do renome deixa o planejamento anterior inteiro e gravável; cópia impossível não troca nada |
| NFR-2 | Revisão do diff: nenhuma dependência nem rede nova |
| NFR-3 | `scripts/check-ui-style.sh`; `PlanBackupScreenshots` conferidas no escuro largo e no claro estreito |
| NFR-4 | Testes em pastas temporárias com dados fictícios, apagadas ao fim |
| NFR-5 | CI verde |

## Sem prova

- Os diálogos de arquivo do sistema (PC e Android) e o app aberto numa janela real não foram exercitados; os testes de
  tela usam seletores simulados.
- No Android houve só a compilação; nada rodou em aparelho.
- A interrupção foi simulada no passo da troca; não houve teste de queda do processo ou de energia, e as cópias não
  forçam a escrita no disco (como o backup de workspace).
- A conversão do `planning.db` interrompida depois da cópia depende da transação das migrações, sem teste novo.

## Observado fora do escopo

Se a gravação do arquivo falha no meio, o arquivo escolhido fica incompleto, inclusive quando substitui um backup bom
de mesmo nome. É o comportamento dos seletores já usados pelo backup de workspace (BL-44).
