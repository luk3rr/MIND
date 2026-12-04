# Qualidade e riscos

Status: draft · Confiança: média

**Verificação.** `make check` passou em 2026-12-03 depois da mudança do projeto Gradle para a raiz; cobertura mínima de 80% de linhas no `core`.

## Riscos

- Android e caneta nunca foram testados num tablet real. [mem: M-27]
- A qualidade da geração com o modelo real não tem ferramenta de medição no app atual (a anterior saiu com o Electron).
- O índice do leitor não foi conferido com PDFs reais variados.
- Os testes de interface dependem da fonte do sistema; nada pode depender de caber na altura da janela.

## Questões em aberto

- A proteção "Liberar a gravação" nasceu para o convívio com a versão anterior; decidir se continua.
- Ainda não há release publicada da versão em Kotlin (BL-32).
