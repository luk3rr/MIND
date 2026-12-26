# Requisitos — capas dos materiais em disco (BL-106)

## Intenção
As capas da aba Materiais são desenhadas de novo a cada abertura do app (só 120 ficam na memória). O dono quer que sejam guardadas em disco, como no Acervo, no desktop e no Android.

## Requisitos
- FR-1: A capa desenhada de um PDF é gravada em disco e lida de lá nas aberturas seguintes, sem abrir o PDF.
- FR-2: PDF substituído ou editado gera capa nova; a antiga é apagada.
- FR-3: Material removido (aqui ou por sincronização) e workspace apagado não deixam capas para trás.
- FR-4: Arquivo de cache ausente, truncado ou ilegível é refeito sem erro para a pessoa.
- FR-5: Só o que aparece na tela é gerado; a rolagem não trava.
- NFR-1: O cache é derivado: não entra em backup nem na sincronização (M-38), e nada muda no banco ou no formato de troca.
- NFR-2: Mesmo mecanismo de arquivos do Acervo; nenhuma dependência nova.
