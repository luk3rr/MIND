# Requirements — list-consistency

Objetivo: Itens, Revisão, Tarefas e Plano se comportam e se chamam do mesmo jeito. Origem: levantamento de
inconsistências de 2026-12-26 (versão 1.16.0), pontos INC-9, 10, 11, 12, 13 e 24; é a frente 3 de 4.

## Decisões do dono

- A barra de seleção em lote tem os mesmos rótulos e a mesma posição; Materiais apagam em lote (INC-9).
- Itens e Revisão mantêm as apresentações e alinham rótulos, filtros e confirmações (INC-10).
- A aba Tarefas cria, move e arrasta como o quadro (INC-11).
- "Novo assunto" abre "Organizar fila" com o cursor no campo de novo assunto (INC-12).

## Requisitos

- RF-1 Uma barra de seleção comum a Materiais, Itens e Revisão; "Apagar" marcados nos Materiais, com confirmação.
- RF-2 Itens e Revisão: mesmos nomes de ação, mesmo aviso após o lote, mesmas entradas "Novo item" e
  "Importar planilha", "Remover tópico" também na Revisão.
- RF-3 Tarefas: "Nova tarefa", "Mover para" e arrastar entre os estados.
- RF-4 "Novo assunto" foca o campo; "Organizar fila" não.
- RF-5 Tocar na linha dos Itens edita; "Descartar" ou "Restaurar" no "Mais" da linha.
- RF-6 Plurais, "Texto" no lugar de "Raw", filtros com maiúscula, "Comentário" e "Comparação".

## Fora do escopo

- Confirmações de descartar e termos de apagar (frente 1); menu de contexto (frente 2); chips, escolhas por botão e
  ação principal por área (frente 4).
- Nenhuma mudança de esquema nem de protocolo de sincronização.
