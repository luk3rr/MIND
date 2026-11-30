# Requisitos — kmp-sync-hardening

## Original request
Seguir com o que dá para fazer sem o tablet real: fechar as pontas da sincronização por rede local (R3): mostrar as falhas das trocas automáticas (BL-30), limpar as cópias de segurança antigas (BL-27), mostrar contagens dos dois lados na tela de conflito (BL-26) e tratar a reabertura do workspace durante a troca, que no Windows fazia a busca falhar sem aviso. Origem: BL-26, BL-27, BL-30 em `.aidlc/backlog.md` e a CI do Windows da R3.

## 1.1 Intenção e medidas de sucesso

**Intenção.** A R3 sincroniza, mas deixa quatro pontas: uma falha numa troca automática desaparece sem aviso; as cópias de segurança crescem sem limite; a escolha num conflito é feita às cegas, sem saber quanto cada lado tem; e abrir o workspace no instante da troca faz a troca falhar no Windows. Esta intent fecha as quatro, sem mudar o protocolo de forma incompatível e sem TypeScript novo.

**Fora.** Fusão por linha (BL-28), outros transportes (BL-29), tablet real, qualquer mudança de interface além das telas da sincronização.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Toda troca que falha, manual ou automática, aparece na tela Dispositivos e na Hoje, com o motivo e a hora, e some quando uma troca dá certo | testes do motor e da interface |
| SM-2 | Um workspace nunca guarda mais que as 5 cópias de segurança mais novas | teste com arquivos temporários |
| SM-3 | A tela de conflito mostra cards, questões e tentativas dos dois lados | teste do protocolo e da tela, aprovação visual |
| SM-4 | Abrir o workspace durante a troca espera a troca terminar, e a troca não falha por isso | teste com a troca e a abertura concorrentes |

## 2.3 Requisitos

| ID | Requisito | Origem |
|---|---|---|
| FR-1 | O estado da sincronização guarda, por aparelho, o último problema (mensagem e hora); uma troca bem-sucedida o apaga; falhas por workspace dentro de uma troca também contam | BL-30, SM-1 |
| FR-2 | A tela Dispositivos mostra o problema do aparelho em destaque, e a Hoje mostra um aviso quando algum aparelho tem problema | BL-30, SM-1 |
| FR-3 | Depois de aplicar um snapshot ou de escolher manter a versão local, a pasta `sync-backups/` do workspace fica com as 5 cópias mais novas; a cópia recém-criada nunca é apagada; erro ao apagar é ignorado | BL-27, SM-2 |
| FR-4 | Cada workspace da lista que o outro aparelho recebe leva um resumo opcional (cards, questões, tentativas); aparelhos sem o campo continuam compatíveis | BL-26, A2 |
| FR-5 | A pendência de conflito guarda o resumo dos dois lados e a tela de conflito os mostra | BL-26, SM-3 |
| FR-6 | Abrir ou reabrir um workspace enquanto uma troca o está substituindo espera o fim da troca | SM-4 |

| ID | NFR |
|---|---|
| NFR-1 | O cálculo do resumo não atrasa a lista: menos de 50 ms num workspace de 10 mil questões |
| NFR-2 | O campo novo do protocolo é opcional e a versão do protocolo continua 1; os vetores existentes seguem valendo |
| NFR-3 | Alvos de 48 dp e botão para toda ação nas telas alteradas [mem: M-22] |

## 2.4 Histórias

| ID | História | FR |
|---|---|---|
| US-1 | Como estudante, quero ver quando a sincronização falhou e por quê, para não achar que meus dados estão iguais quando não estão | FR-1, FR-2 |
| US-2 | Como estudante, quero que o app não encha o disco com cópias de segurança velhas | FR-3 |
| US-3 | Como estudante, quero ver quanto cada lado tem antes de escolher qual versão manter | FR-4, FR-5 |
| US-4 | Como estudante, quero que a sincronização funcione mesmo se eu mexer no app durante a troca | FR-6 |
