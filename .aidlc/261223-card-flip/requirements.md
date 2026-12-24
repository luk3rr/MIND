# Requisitos — virar o card

## Original request
Melhorar a animação do card no estudo: uma animação em que o card vire como um card de verdade ao revelar a resposta.

## 1.1 Intent capture
Hoje a resposta surge embaixo da pergunta, sem transição. Quem estuda quer ver o card virar.

## 1.4 Scope
- Dentro: tela Estudar (cards): giro ao revelar, entrada do próximo card, opção para desligar, testes e provas no PC e no emulador.
- Fora: Praticar, pré-teste, gestos de arrastar para virar ou avaliar, som e vibração.

## 2.3 Requirements
- FR-1: ao revelar (botão ou Espaço), o card gira 180° em torno do eixo vertical, como uma página, em 350 ms.
- FR-2: a frente mostra só a pergunta; o verso mostra a linha de contagem, a pergunta discreta (com as imagens dela), a resposta, as imagens, a fonte e "Ver no PDF", sem espelhar.
- FR-3: a altura do card acompanha a face sem salto.
- FR-4: o card seguinte (nota, desfazer, descartar, troca de filtro) entra deslizando em 200 ms; editar o card da tela não desliza.
- FR-5: Aparência ganha "Animações do card" (ligadas por padrão), lembrada neste aparelho; desligada, a troca é imediata.
- NFR-1: a animação é só visual: as notas e os atalhos (Espaço, 1 a 4, Ctrl+Z) valem desde o primeiro quadro.
- NFR-2: no Android, "remover animações" do sistema zera a duração (comportamento do Compose).
- NFR-3: controles e cores só do padrão do guia de estilo, que ganha uma seção sobre movimento.
