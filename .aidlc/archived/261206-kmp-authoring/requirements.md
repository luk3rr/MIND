# Requisitos — kmp-authoring

## Original request
Seguir com o que dá para fazer sem o tablet (pedido do autor: "siga"). Terceira fatia da R6a: criar itens à mão no app novo, sem rede e sem IA: `items:create` e `source:resolve`. Origem: R6 em `.aidlc/roadmap.md`; imagens ficam para a R6c.

## Intenção e medidas
O app novo revisa os rascunhos, mas não deixa escrever um card ou uma questão e ligá-lo a um trecho de um material. Esta fatia traz isso.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | `items:create` e `source:resolve` dão as mesmas respostas e gravam as mesmas linhas (item, execução sintética, tópico) que o TypeScript | cenário gravado pelos handlers reais e repetido no Kotlin |
| SM-2 | O banco gravado abre no núcleo do Electron | `reopen.ts` |
| SM-3 | A tela Revisão tem "Novo item": card ou questão, tópico e fonte conferida no material | testes de tela e aprovação visual |

## Requisitos
- FR-1: as regras do rascunho (campos vazios, lacuna, veredito, letras, alternativas repetidas, resposta) dão as mesmas mensagens do TypeScript.
- FR-2: o item nasce aprovado, numa execução sintética por origem e material; o tópico novo é criado.
- FR-3: `source:resolve` acha o texto inteiro, só o começo (a partir de 15 caracteres) ou nada, ignorando espaços, caixa, aspas e ligaduras.
- FR-4: imagens no rascunho são recusadas com `VALIDATION_ERROR` (R6c).
- NFR-1: sem TypeScript novo no app; cenários só em `scripts/parity/`.
