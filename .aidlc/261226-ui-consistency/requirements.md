# Requirements — ui-consistency

Objetivo: Esc no PC fecha só o que está por cima, sem perder o digitado. Origem: levantamento de inconsistências de
usabilidade de 2026-12-26 (versão 1.16.0), ponto 3. Os demais pontos aprovados pelo dono saíram deste intent e são feitos
por outras frentes, com intents próprios.

## Requisitos
- RF-1 Esc no PC fecha só o que está por cima (menu, diálogo, campo, tela), nessa ordem, sem perder o digitado.

## Causa
A janela do desktop entregava o Esc ao app antes de o Compose entregá-lo ao diálogo ou menu aberto. O "voltar" do app
passa a se registrar no mesmo despachante dos diálogos, e quem foi composto por último responde primeiro. A classe
`BackKey` deixa de existir.
