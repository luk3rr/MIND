# Requisitos — planning-backup (BL-43)

> **Situação: requisitos e mockup aprovados pelo dono em 2026-12-05.**

## Original request

Abrir a intent do backup do planejamento de estudos (BL-43) e levá-la até o código verificado. [reescrito, M-19]
[src: .aidlc/backlog.md BL-43]

## 1.1 Intent & stakeholders

**Problema.** O planejamento vive só no `planning.db` da pasta de dados: perde-se com o disco ou com a pasta e não
passa a outra máquina. [src: 261204-study-planning D-18]

**Intenção.** Guardar o planejamento num arquivo próprio, que a pessoa exporta e importa, e não converter o banco dele
sem antes guardar uma cópia.

**Interessados.**

| Papel      | Quem |
|------------|------|
| Decide     | O autor do projeto |
| Afetado    | Quem usa o planejamento de estudos |
| Consultado | As intents 261204-study-planning e 261204-sync-format-conversion e o backup por workspace (261210-kmp-backup) |

**Sinais de sucesso.**

| ID   | Sinal |
|------|-------|
| SM-1 | Um planejamento exportado numa pasta de dados e importado em outra aparece igual (fila, atual, "visto há", raias, tarefas, categorias, tags, prazos) |
| SM-2 | Nenhuma importação ou conversão perde o planejamento que havia: sempre sobra uma cópia dele |
| SM-3 | Um arquivo que não serve é recusado com o motivo, sem mudar nada |

### Decisões do dono

| ID  | Decisão | Origem |
|-----|---------|--------|
| D-1 | Arquivo próprio com exportar e importar; sem cópia automática periódica | Q1, 2026-12-05 |
| D-2 | Importar sobre um planejamento existente substitui tudo, com confirmação e cópia automática do anterior | Q2 |
| D-3 | As ações ficam na aba Ciclo do Plano | Q3 |
| D-4 | Commits direto na `main` [mem: M-36] | Q4 |
| D-5 | Rota: 1.1, 1.4, 1.6, 2.1 (reuso), 2.3, 2.5, 2.6, 2.7, 2.9, 3.5, 3.6; sem Operations | Q5 |
| D-6 | Ficam as 5 cópias mais recentes feitas ao importar | Q6 |
| D-7 | Entra a cópia antes de converter o `planning.db` para um formato novo | Q7 |

### Assumptions & open questions

- Nenhuma.

## 1.4 Scope

| Dentro | Fora |
|---|---|
| Exportar o planejamento num `.zip` | Cópia automática periódica ou em pasta escolhida (D-1) |
| Importar o arquivo, substituindo o que houver, com cópia do anterior | Juntar dois planejamentos (BL-42) |
| Cópia antes de converter o `planning.db` | Tela que lista e restaura as cópias automáticas |
| Importar quando o planejamento atual não abre | Ajustes do aparelho (faixa recolhida) e os workspaces ligados, que têm o backup próprio |

### Assumptions & open questions

- Nenhuma.

## 2.3 Requirements

### Funcionais

| ID    | O app deve | Aceite | Origem |
|-------|------------|--------|--------|
| FR-1  | Exportar o planejamento num arquivo cujo nome a pessoa escolhe, sugerido como `mind-planejamento-<data>.zip` | O arquivo tem um manifesto e uma cópia consistente do banco; também funciona em somente leitura; sem planejamento, não há o que exportar | D-1 |
| FR-2  | Importar um arquivo exportado, mostrando antes o que ele tem | Data da exportação, assuntos na fila, concluídos e tarefas; cancelar não muda nada | D-2 |
| FR-3  | Substituir o planejamento existente só depois de confirmação que compara o atual com o do arquivo | O botão de confirmar usa `danger`; depois, fila, boards e categorias são os do arquivo | D-2 |
| FR-4  | Antes de substituir, guardar o planejamento atual em `planning-backups/` da pasta de dados, no mesmo formato do arquivo, e dizer onde | Se a cópia falhar, nada é trocado; a cópia pode ser importada de volta | D-2 |
| FR-5  | Manter as 5 cópias mais recentes feitas ao importar | A sexta importação remove a mais antiga delas, e nenhum outro arquivo | D-6 |
| FR-6  | Antes de converter o `planning.db` para um formato novo, guardar uma cópia em `planning-backups/` e não apagá-la | Se a cópia falhar, nada é convertido | D-7 |
| FR-7  | Recusar, com o motivo, arquivo que não é `.zip`, não é backup do planejamento, vem de versão mais nova, tem membros indevidos, é grande demais ou traz banco ilegível | O planejamento fica como estava | SM-3 |
| FR-8  | Aceitar backup de formato anterior, convertendo a cópia importada | O arquivo original não muda | M-41 |
| FR-9  | Permitir importar quando o planejamento atual não abre, guardando antes os arquivos como estão | Os arquivos antigos ficam em `planning-backups/` | SM-2 |
| FR-10 | Oferecer Exportar e Importar num menu "Mais" do Ciclo, e Importar no aviso de planejamento vazio e no de falha | Em somente leitura, Importar fica desligado; enquanto grava ou lê, as ações esperam | D-3 |
| FR-11 | Depois de importar, mostrar o planejamento novo, sem desfazer de avanço, filtros ou board do anterior | O atual e o "visto há" são os do arquivo | D-2 |
| FR-12 | Dar ao banco importado uma identidade de escrita nova neste aparelho | O identificador de quem escreve difere do de origem; o que veio no arquivo conserva a origem | 261204-study-planning ADR-6 |

### Não funcionais

| ID    | Requisito | Verificação | Origem |
|-------|-----------|-------------|--------|
| NFR-1 | A troca do planejamento é tudo ou nada: interrompida, fica o anterior ou o novo, inteiro | Teste de falha em cada passo | 261204-study-planning NFR-6 |
| NFR-2 | Nenhuma dependência, porta ou chamada de rede nova | Revisão | M-37, M-38 |
| NFR-3 | Telas seguem o guia de estilo, nos dois temas e abaixo de 840 dp; no Android usa o seletor de arquivos já usado pelo backup de workspace | `scripts/check-ui-style.sh`, testes de tela, capturas | M-35, M-22 |
| NFR-4 | Testes só com dados fictícios em pastas temporárias apagadas ao fim; fixtures intocadas | Testes | M-21, M-39, M-43 |
| NFR-5 | Linux, Windows e Android continuam passando no CI | CI | M-36 |

### Rastreio

| Sinal | Requisitos |
|---|---|
| SM-1 | FR-1, FR-2, FR-8, FR-11, FR-12 |
| SM-2 | FR-3, FR-4, FR-5, FR-6, FR-9, NFR-1 |
| SM-3 | FR-7 |

### Assumptions & open questions

- ASSUMPTION A-1: o limite das 5 cópias (D-6) vale só para as feitas ao importar; as de antes de converter e os
  arquivos de um planejamento ilegível nunca são apagados.
- ASSUMPTION A-2: importar é a saída para um planejamento que não abre (FR-9).
- ASSUMPTION A-3: no Android a pasta de dados é privada do app, então as cópias de `planning-backups/` não se alcançam
  pelo seletor de arquivos; sem tela de restauração nesta intent (o uso é no PC) [mem: M-27].
