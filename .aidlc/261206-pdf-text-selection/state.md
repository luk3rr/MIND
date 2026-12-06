# AI-DLC State — pdf-text-selection

- Intent: 261206-pdf-text-selection
- Status: COMPLETE
- Profile: classic com mockup (rota enxuta, decidida pelo dono em 2026-12-06)   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: MIND
- Switches: collaborators=off reviewers=off plan_approval=on walking_skeleton=off iteration=unit-major autonomy=gated
- Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` por unit (só os módulos tocados); `make check` no fim (aprovado 2026-12-06)
- Language: chat=pt-BR files=pt-BR
- Current: phase=construction stage=3.5 Code Generation (UNIT-5)   Updated: 2026-12-06
- Entrega: commits direto na `main` (D-2); backlog BL-55 (item 52 do dono)

## Route
Legend: [x] done · [>] current · [ ] pending · [S] skipped (reason) · [!] needs redo

### Ideation e Inception
- [x] 1.1 Intent capture
- [x] 1.4 Scope
- [x] 1.6 Rough mockups
- [S] 2.1 Reverse engineering (reuso da codekb; lida de novo só a parte do leitor)
- [x] 2.3 Requirements
- [x] 2.5 Refined mockups
- [x] 2.6 Domain design
- [x] 2.7 Units of work
- [x] 2.9 Delivery planning

### Construction
- [>] 3.5 Code generation por unit
- [ ] 3.6 Build and test

## Decisões do dono (2026-12-06)

- D-1: uma intent só, com PDFs de texto e escaneados (a divisão em duas, recomendada, foi recusada).
- D-2: commits direto na `main`.
- D-3: arrastar com o mouse seleciona texto, como num navegador, também fora das linhas (até o ponto mais próximo) e atravessando páginas.
- D-4: o botão de marcar sai de vez.
- D-5: ao soltar, aparece uma barra flutuante junto ao fim da seleção; Ctrl+C copia e Esc limpa.
- D-6: duplo clique seleciona a palavra, triplo a linha; shift+clique estende.
- D-7: texto do PDF ou escaneado é escolhido por página; o OCR com posição das palavras roda sob demanda na primeira vez que a página é tocada e fica em cache de arquivo, sem migração e sem sincronizar.
- D-8: Alt + arrastar desenha o retângulo de área para recortar figura (a barra oferece "Recortar imagem").
- D-9: a citação do item guarda a página onde o trecho citado começa (sem mudar o banco); a conferência da fonte busca nas páginas da seleção.
- D-10: o limite de 8000 caracteres da geração com o modelo continua, com aviso na barra.

## Units (preenchido em 2.7)

| Unit | Depende de | Status | Verified |
|---|---|---|---|
| UNIT-1 Núcleo | - | verified | 2026-12-06 |
| UNIT-2 Dados e OCR | UNIT-1 | verified | 2026-12-06 |
| UNIT-3 Modelo da seleção | UNIT-1 | verified | 2026-12-06 |
| UNIT-4 Gestos e barra | UNIT-3 | done | `make quality` e `:ui:desktopTest` verdes |
| UNIT-5 Capturas e docs | UNIT-2, UNIT-4 | done | capturas dos dois temas conferidas |

## Open assumptions

- A-1 (2.3): ordem de leitura do PDF, sem tratar colunas independentes — confirmed: yes (gate 1)
- A-2 (2.3): Alt é o modificador do retângulo de área — confirmed: yes (gate 1)
- A-3 (2.3): Alt + arrastar pode ser tomado pelo gerenciador de janelas no Linux — a provar no uso real

## Memory candidates
