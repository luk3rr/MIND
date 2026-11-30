# Requisitos — kmp-practice-filters

## Original request
Seguir com o que dá para fazer sem o tablet. Primeira intent: a tela Praticar do app novo passa a deixar escolher o tópico, o material e o tipo das questões e como misturar os grupos, como o núcleo já permite. Origem: BL-25 em `.aidlc/backlog.md`.

## Intenção e medidas
Hoje a tela Praticar só pratica "tudo", com a mistura por tópico ligada ou desligada nos ajustes. O estudante quer treinar um tópico ou um material de cada vez e escolher se os grupos se alternam.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Escolher tópico, material ou tipo restringe a fila e as contagens da tela só a esse recorte | testes do modelo e da tela |
| SM-2 | Escolher "misturar por tópico" ou "por material" alterna os grupos; "não misturar" mantém a ordem | testes do modelo |
| SM-3 | O recorte e a mistura valem para a sessão e recomeçam a fila ao mudar | testes do modelo |

## Requisitos
| ID | Requisito |
|---|---|
| FR-1 | A tela mostra, com as quantidades de questões, as opções de tópico, de material e de tipo (as facetas do workspace), cada uma com a escolha "Todos" |
| FR-2 | Mudar o tópico, o material ou o tipo recomeça a fila com esse filtro nos pedidos de questão e nas contagens |
| FR-3 | A tela oferece a mistura "Não misturar", "Por tópico" e "Por material"; sem escolha explícita vale o ajuste "alternar tópicos" já existente |
| FR-4 | Toda ação tem botão com alvo de 48 dp [mem: M-22] |
| NFR-1 | Sem mudança no núcleo nem no protocolo; só interface e modelo |

## Histórias
- US-1: como estudante, quero praticar só um tópico (ou material, ou tipo) de questões (FR-1, FR-2).
- US-2: como estudante, quero alternar os tópicos ou os materiais da fila (FR-3).
