# Design — kmp-selection

- `core/generation/Selection*.kt`: prompts, schemas e leitura das respostas, e o `SelectionService`, que aplica as mesmas conferências da geração (válido, autocontido, tipo pedido, citação de 15 a 300 caracteres dentro do trecho, sem repetição).
- Na tela, `SelectionGeneration` guarda o pedido e os rascunhos; fechar descarta o que não foi salvo. "Editar" abre o "Novo item" preenchido e marca o rascunho como salvo quando o formulário grava.
- Paridade: `fixtures/parity/selection/` guarda os passos e cada pergunta feita ao modelo; o teste em Kotlin só responde a uma pergunta idêntica.
