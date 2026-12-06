# Requirements — material-folders-tags

## Original request

(Reescrita, M-19.) O dono quer organizar os materiais da biblioteca em pastas, de um único nível por enquanto (por exemplo, os PDFs de um mesmo site numa pasta), e dar tags aos materiais com filtro por elas. As tags dos materiais se comportam como as dos cartões do board, com as já criadas à disposição para escolher rápido (componente `TagPicker`, intent 261206-tag-picker). Quer atalhos no estilo vim onde der, sem disparar durante a digitação (como no leitor, 261206-reader-keys). O formato do banco muda: a mudança entra na sincronização e na fusão (uid, gatilhos do change log, classificação de toda coluna), no backup do workspace e na conversão do formato, sem quebrar workspaces existentes. Apagar pasta, nome, filtro combinado e demais desenhos são do dono.

## 1.1 Intent & stakeholders

- Dono do MIND, que estuda com muitos materiais (PDFs, páginas da web, textos) e hoje os vê numa lista única.
- Valor: achar e escolher materiais depressa, e agrupar os de uma mesma origem ou assunto.

## 1.4 Scope

### Dentro
- Pasta de um nível: criar, renomear, apagar; material em uma pasta ou em "Sem pasta".
- Tags livres por material, com sugestões das já usadas (`TagPicker`).
- Filtro na Biblioteca (painel de pastas e tags acima da tabela), na lista de materiais do Gerar itens e na busca por texto.
- Mover materiais: seleção na tabela e "Mover para…".
- Banco: migração; sincronização e fusão; backup do workspace; conversão de workspaces existentes com cópia.
- Mockups HTML nos dois temas (M-12, M-23); guia de estilo atualizado se o padrão mudar (M-35).

### Fora
- Pastas dentro de pastas; material em mais de uma pasta.
- Gerar itens a partir de uma pasta inteira de uma vez.
- Renomear tag em massa e tela de cadastro de tags.
- Teclas no estilo vim na Biblioteca: por decisão do dono, o vim fica só no leitor de PDF por enquanto (D-11).

### Decisões do dono
Ver `audit.md` (D-1 a D-11).

### Assumptions & open questions
(sem perguntas abertas no escopo)

## 2.1 Reuso da codekb

Brownfield com codekb atual (`.aidlc/codekb/MIND/`). Lido para esta intent: `data-model.md` e `docs/sync-protocol.md` (linhas, uid, gatilhos, fusão), `docs/guides/style-guide.md`, intents `261205-sync-merge-exchange`, `261204-sync-format-conversion`, `261205-planning-backup`, `261206-tag-picker`, `261206-reader-keys`. Achados que moldam o desenho: o tópico é o análogo mais próximo da pasta (nome único sem diferenciar maiúsculas, apagado por marca, junção por `merged_into`); a etiqueta `task_tag` do planejamento é o análogo da tag (uid derivado do par, apagado por marca, sem "apagado vence"); toda coluna de tabela sincronizada precisa estar em `WORKSPACE_RULES` ou em `local` (há teste que cobra); o backup do workspace leva o banco inteiro e o manifesto grava a revisão do esquema, então tabelas novas entram sem código novo, mas precisam de prova; a Biblioteca já tem filtro local por nome, busca por texto, paginação e ordenação.

## 2.3 Requirements

### Functional
| ID | Requirement | Rationale | Acceptance criteria | Priority | Source |
|---|---|---|---|---|---|
| FR-1 | A pessoa cria uma pasta dando um nome. O nome é aparado, tem de 1 a 80 caracteres e não repete o de outra pasta (sem diferenciar maiúsculas). | Agrupar materiais, como os PDFs de um site | Dado nome livre, quando cria, a pasta aparece no painel com 0 materiais; nome vazio, longo ou repetido é recusado com mensagem e nada é gravado | Must | D-3, D-9 |
| FR-2 | A pessoa renomeia uma pasta com as mesmas regras do nome. | Corrigir nome | Renomear para o próprio nome só mudando maiúsculas é aceito; para o nome de outra pasta, recusado | Must | D-3 |
| FR-3 | A pessoa apaga uma pasta: os materiais dela voltam para "Sem pasta" e nenhum material é apagado. O diálogo diz quantos voltam e usa o botão `danger`. | Decisão do dono | Dado pasta com 4 materiais, quando apaga, os 4 estão em "Sem pasta" com as mesmas tags; a pasta some do painel; se era a escolhida, o filtro vira "Todos os materiais" | Must | D-7 |
| FR-4 | Todo material está em uma só pasta ou em "Sem pasta" (o estado de todos os materiais de hoje). | Um nível, uma pasta | Material novo, sem escolha, nasce em "Sem pasta" | Must | D-3 |
| FR-5 | A pessoa move um ou vários materiais para uma pasta ou para "Sem pasta", marcando-os na tabela (caixas de seleção, também "marcar todos" da página) e usando "Mover para…", ou pelo "Mais" da linha. O diálogo oferece "Nova pasta e mover". | Decisão do dono | Dado 2 materiais marcados, quando move para a pasta P, os 2 aparecem em P e a seleção é limpa; "Nova pasta e mover" cria a pasta e move, tudo numa gravação | Must | D-6 |
| FR-6 | Material adicionado (arquivo ou página da web) com uma pasta escolhida no painel entra nessa pasta. | Caso de uso: PDFs de um site numa pasta | Dado a pasta P escolhida, ao adicionar um arquivo, ele aparece em P (ver Q-1) | Must | D-12 |
| FR-7 | A pessoa dá tags a um ou vários materiais com o `TagPicker`: tag livre, sem diferenciar maiúsculas, sugestões vindas das tags já usadas em materiais, sem duplicar no material. Tag tem de 1 a 40 caracteres, sem espaço nas pontas; um material tem até 30 tags. | Decisão do dono | Dado "Prova" e depois "prova" no mesmo material, fica uma só, com a grafia já existente; várias tags para vários materiais são gravadas de uma vez | Must | D-4 |
| FR-8 | A pessoa tira uma tag de um ou vários materiais. Uma tag que nenhum material usa deixa de existir nas sugestões e no filtro. | Tag livre | Dado a última ocorrência removida, a tag some das sugestões | Must | D-4 |
| FR-9 | A Biblioteca tem um painel de pastas (Todos os materiais, Sem pasta, cada pasta em ordem alfabética, com a contagem) e, acima da tabela, as tags em uso como filtro. O filtro mostra os materiais que estão na pasta escolhida E têm todas as tags marcadas; o filtro por nome e a ordenação atuais continuam e combinam. | Decisões do dono | Dado pasta Cálculo I e #prova, só os materiais com as duas coisas; "Limpar filtro" volta ao total; um resumo diz "n de m materiais" | Must | D-5, D-10 |
| FR-10 | A tabela de materiais mostra as colunas Pasta e Tags (as secundárias saem do cabeçalho quando falta largura, pela regra das tabelas). | Ver a organização | Em tela larga as duas colunas aparecem; em tela estreita abrem sob a linha | Must | guia de estilo |
| FR-11 | A busca por texto da Biblioteca procura só nos materiais do filtro ativo e o resumo diz que o filtro está ativo. | Decisão do dono | Dado filtro ativo, os trechos achados são só de materiais que passam por ele | Must | D-8 |
| FR-12 | A lista de materiais do Gerar itens tem a mesma faixa de filtro (pasta e tags). A geração continua por material. | Decisão do dono | Dado filtro, só os materiais dele aparecem para escolher; gerar funciona como hoje | Must | D-8 |
| FR-13 | O painel de pastas é fixo ao lado em telas largas e vira gaveta abaixo de 700 dp. | Guia de estilo | Em tela estreita o botão "Pastas" abre a gaveta | Must | guia de estilo |
| FR-14 | Quando outro aparelho está escrevendo (sem permissão de escrita aqui), criar, renomear, apagar, mover e editar tags ficam escondidos ou desativados, como as demais ações. | Regra do app | Em modo só leitura nenhuma dessas ações grava | Must | convenção |
| FR-15 | Pastas, o vínculo do material com a pasta e as tags viajam na sincronização e se fundem pelas regras do protocolo: pasta apagada vence; pastas de mesmo nome (sem diferenciar maiúsculas) criadas em aparelhos diferentes são juntas numa só e os materiais passam para a que fica; tag removida num aparelho e escrita depois noutro volta; material movido para pasta apagada em outro aparelho aparece em "Sem pasta". | Decisão do dono (D-9) | Provado com sequências aleatórias de semente fixa (M-42) e uma varredura larga registrada | Must | D-9, M-42 |
| FR-16 | Todo workspace existente converte para o formato novo sem perder nada: os materiais ficam em "Sem pasta", sem tags, e uma cópia recuperável do banco é feita antes (M-45). Um banco de revisão mais nova que o app continua sendo recusado, não alterado. | Pedido do dono, M-45 | Provado abrindo um banco da revisão anterior (cópia de teste), conferindo as leituras antes e depois (M-44) e a cópia | Must | pedido, M-41, M-45 |
| FR-17 | O backup do workspace leva pastas, vínculos e tags; importar um backup da revisão anterior converte, e a importação como workspace novo mantém tudo. | Pedido do dono | Exportar e importar devolve as mesmas pastas, vínculos e tags | Must | pedido |
| FR-18 | Material apagado some das contagens e das tags em uso; pastas e tags de outro material não mudam. | Consistência | Dado o último material com a tag T apagado, T sai das sugestões | Must | consistência |
| FR-19 | O histórico da sincronização mostra pastas como um tipo próprio (nome e contagem), como mostra tópicos e materiais. | Consistência | Troca que traz uma pasta nova lista "Pastas" com o nome | Should | consistência |

### Non-functional
| ID | Category | Measurable target | Verification | Source |
|---|---|---|---|---|
| NFR-1 | Compatibilidade de dados | Nenhuma coluna ou tabela nova fica sem classificação (viaja ou é local); `deleted_at` em vez de `DELETE` | Teste de classificação das colunas e dos gatilhos do change log | docs/sync-protocol.md |
| NFR-2 | Segurança dos dados | Conversão só age se a cópia do banco antes dela deu certo; interrupção simulada não deixa banco pela metade | Teste com falha simulada | M-45 |
| NFR-3 | Convergência | Aparelhos que receberam as mesmas versões em qualquer ordem ficam iguais | Sorteios de semente fixa na suíte e varredura larga registrada | M-42 |
| NFR-4 | Desempenho | Listar e filtrar 5.000 materiais com tags em menos de 500 ms no PC, e as leituras iguais às do código anterior para os dados de antes | Teste em workspace grande fictício; comparação antes e depois | M-44 |
| NFR-5 | Interface | Controles só de `ui/controls`, cores só do tema, sem atalhos de teclado novos (D-11), telas vistas nos dois temas e abaixo de 840 dp | `scripts/check-ui-style.sh`, mockup, capturas | M-35, M-12, M-23 |
| NFR-6 | Testes | Só dados fictícios em pastas temporárias que os testes apagam; `fixtures/parity/` intacto | Revisão e `allTests` | M-21, M-39, M-43 |

### Constraints
- Esquema novo vai em `data/migrations/workspace/0013_*.sql` e nos `.sq` do SQLDelight; o AGP não sobe.
- Pasta de um nível; material em uma pasta só (D-3). Sem teclas do vim (D-11).

### Out of scope
Ver 1.4. Também: ordenar pastas à mão, cor ou ícone de pasta, pastas compartilhadas por aparelho, renomear tag em massa.

### Glossary
- **Pasta:** grupo de um nível de materiais. **Sem pasta:** estado de um material fora de qualquer pasta (não é uma linha do banco). **Tag:** rótulo livre do material.

### Assumptions & open questions
- A-1: o filtro (pasta e tags) não é lembrado entre sessões; abre em "Todos os materiais", sem tags.
- A-2: pastas ordenadas por nome, sem diferenciar maiúsculas.
- Q-1 (respondida, D-12): material adicionado com uma pasta escolhida entra nela (FR-6).
- Q-2 (respondida, D-13): pastas em ordem alfabética (A-2).

