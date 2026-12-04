# Visão geral

Status: draft · Confiança: alta

**Propósito.** Ferramenta de estudo local-first: importa materiais próprios (PDF, Word, Markdown, texto, páginas web), gera flashcards e questões que citam o trecho de origem e agenda revisões com FSRS. [src: README.md]

**Forma.** App em Kotlin Multiplatform (Compose) para Linux, Windows e Android. O uso hoje é no desktop; o Android compila, mas ainda não foi usado num tablet. [src: settings.gradle.kts; mem: M-27]

**Telas.** Menu com Hoje, Biblioteca (Materiais, Itens), Gerar (Gerar, Revisão), Estudar (Cards, Questões, Caderno de erros), Estatísticas (Desempenho, Tempo) e Chat; Configurações (Geral, Dispositivos) no rodapé. [src: docs/development.md]

**Vocabulário.** *workspace* (conjunto isolado de materiais e estudo, com banco e pasta próprios); *material* (arquivo importado); *chunk* (trecho de um material, com página e seção); *item* (cartão ou questão); *run* (uma geração); *tópico* (rótulo de item); *job* (tarefa em segundo plano).

**História.** Houve uma versão em Python (tag `legacy-python`) e uma em Electron/TypeScript (até o commit `546ad9c`). O app atual mantém o formato de dados da versão em Electron e usa a mesma pasta. [mem: M-11, M-33]
