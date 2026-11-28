# Requisitos — kmp-practice-notebook

## Original request

Pedido do autor, reescrito pela intenção (regra M-19: os artefatos do AI-DLC não guardam as mensagens literais).

Abrir a intent R4b do roadmap (`.aidlc/roadmap.md`, BL-24), a segunda metade da R4: levar para o app multiplataforma a prática, o pré-teste e o feedback postergado, o caderno de erros, criar, renomear e apagar workspaces e os tópicos da revisão, no desktop e no Android, em Compose, offline. Condições:

- mesmo critério de paridade com o núcleo TypeScript: fixtures gravadas pelo TS, repetidas pelo Kotlin, e reabertura das cópias no Electron;
- o app novo grava só numa cópia dos dados, nunca na pasta do Electron;
- o tablet real ainda não está disponível; o trabalho segue no desktop e no emulador `tablet`.

Origem: BL-24 / R4b do roadmap. Depende da R4 primeira metade (concluída).
