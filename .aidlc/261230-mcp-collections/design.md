# Desenho — mcp-collections

- Tudo pelo `CollectionsService`/`CollectionsStore`; nada escreve no banco por fora.
- Operação nova no serviço: pôr ou tirar **um** par numa transação (`setMembership` troca o conjunto inteiro e perderia
  uma mudança feita na tela entre ler e gravar).
- `dryRun` das coleções: confere com `load()` e a regra de nome, sem gravar, sem criar o banco nem identidade de workspace.
- Nome de coleção: sem diferenciar maiúsculas; vivos são únicos, e se houver dois o erro lista os uids.
- Já está na coleção (ou já está fora): sem efeito, `changed: false`.
- Correção: `saveLink(.., present=false)` marca também as linhas do par que vieram de coleções unidas (`merged_into`);
  sem isso a saída não tem efeito.
- `list_plan_tasks`: entram tarefas enquanto couber; o resto fica para `nextOffset`. Sem corte, a resposta é a de antes.
- `get_plan_task`: exatamente um entre `taskUid` e `id`; `id` é `ESTAT-3`, ou só o número junto do assunto.
