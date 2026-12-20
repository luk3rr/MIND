# Requisitos — multi-import

## Original request

Pedido do dono, reescrito (M-19): poder selecionar vários PDFs de uma vez para enviá-los todos ao MIND, em vez de
importar um por vez. Item BL-89 do backlog.

## 1.1 Contexto

Hoje a Biblioteca tem "Adicionar arquivo", que abre o seletor do sistema e importa um único arquivo (`pickFile` devolve
um `PickedFile`; `BibliotecaModel.addFile`). O núcleo já aceita uma lista (`MaterialImportApi.importFiles`) e devolve
os materiais criados e os erros por arquivo, então a mudança está na interface e nos seletores do PC e do Android. Não
existe detecção de repetidos: o mesmo arquivo escolhido duas vezes vira dois materiais.

## 1.4 Decisões do dono (2026-12-20)

| ID | Decisão |
|---|---|
| D-1 | Vale para materiais no PC, materiais no tablet e arrastar para a janela no PC (arquivos e pasta). O Acervo fica de fora |
| D-2 | Todos os formatos aceitos hoje (PDF, Word, Markdown, texto), misturados na mesma seleção |
| D-3 | Arquivo que já existe como material: perguntar antes, com diálogo para importar ou pular |
| D-4 | Cada arquivo aparece na lista como "importando"; os bons entram e um aviso final lista os que falharam e o motivo |

## 2.3 Requisitos

- FR-1 (Must): "Adicionar arquivo" vira "Adicionar arquivos": o seletor do PC (diálogo do sistema) e o do Android
  permitem marcar vários arquivos de uma vez; escolher um só continua funcionando como hoje.
- FR-2 (Must): só entram os formatos aceitos (`extensions`); um arquivo de outro formato vira erro no resumo, sem
  impedir os demais.
- FR-3 (Must): PC: soltar arquivos, ou uma pasta, sobre a Biblioteca importa o que for aceito. Uma pasta é percorrida
  com as subpastas, ignorando links simbólicos e o que não for formato aceito, até 500 arquivos (acima disso o resumo
  avisa que o resto foi ignorado). Enquanto se arrasta, a Biblioteca mostra um aviso "Solte para adicionar".
- FR-4 (Must): repetido = já existe um material do workspace com o mesmo nome de arquivo (o nome como o material o
  guarda, sem diferenciar maiúsculas), ou o mesmo nome aparece duas vezes na própria escolha. Havendo repetidos, um só
  diálogo lista os nomes e oferece "Importar mesmo assim", "Pular repetidos" e "Cancelar" (cancelar não importa nada).
- FR-5 (Must): os arquivos são adicionados um de cada vez, e a lista se atualiza a cada um (linha "importando", como
  hoje). Um aviso mostra "Adicionando n de N…" e, ao fim, o resumo: quantos entraram, quantos foram pulados como
  repetidos e a lista dos que falharam, com o motivo de cada um (formato, tamanho acima do limite, falha de leitura).
- FR-6 (Must): a pasta escolhida no painel da Biblioteca recebe todos os materiais adicionados, como no arquivo único.
- FR-7 (Should): quem não pode escrever (workspace sem permissão) não vê o botão nem a área de soltar.
- NFR-1: só um arquivo fica na memória por vez (a seleção guarda apenas nomes e uma leitura sob demanda), para 20 PDFs
  grandes não estourarem o heap.
- NFR-2: sem mudança no banco, no protocolo de sincronização nem no Acervo.
- NFR-3: telas conforme `docs/guides/style-guide.md`, nos dois temas; alvos de toque no tablet.

## Fora do escopo

Acervo (livros), diferenciar repetidos pelo conteúdo (exigiria guardar um hash no banco; fica como possível item de
backlog), cancelar uma importação em andamento, arrastar no Android.

### Assumptions & open questions

- A-1: "mesmo nome" é a regra de repetido (sem hash de conteúdo). Proposta, a confirmar neste gate.
- A-2: pasta arrastada percorre subpastas, com teto de 500 arquivos. Proposta, a confirmar neste gate.
