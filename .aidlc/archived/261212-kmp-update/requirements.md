# Requisitos — kmp-update

## Original request
Seguir até poder aposentar o TypeScript. Fatia: o aviso de nova versão (`update:*`), mantido como hoje (M-31).

## Requisitos
- FR-1: o núcleo responde `update:state`, `check`, `setEnabled`, `dismiss` e `openRelease` como o TypeScript, consultando a última release no GitHub e só abrindo páginas do repositório do projeto.
- FR-2: o app instalado no desktop verifica 10 s depois de aberto e a cada 24 h, avisa em uma faixa ("Ver a nova versão", "Agora não") e tem em Configurações o liga/desliga, a versão instalada e "Verificar agora".
- NFR-1: a consulta é um GET anônimo; nada sobre a pessoa ou os materiais sai do computador. Os testes não usam a rede.

## Fora desta intent
Instalação automática (continua manual) e aviso no Android.
