# Requisitos — sonarcloud-ci

## Original request

Intenção reescrita (M-19): enviar a análise do MIND ao SonarCloud pelo CI, em push na `main` e em PRs do próprio
repositório, com a cobertura dos testes que o CI já roda no Linux, sem rodá-los duas vezes e sem aumentar muito o tempo
do CI. A análise automática fica desligada. Achados e quality gate são apenas relatados.

## Contexto

Projeto `luk3rr_MIND` (organização `luk3rr`, público). A última análise era de 2026-11-20 (`fe5170d`). O segredo
`SONAR_TOKEN` já existe no GitHub e nenhum workflow o usava.

## Requisitos

- FR-1: push na `main` e PR do próprio repositório que mudem o app enviam a análise.
- FR-2: a análise leva a cobertura dos testes de `core`, `data` e `ui` rodados no job Linux.
- FR-3: sem `SONAR_TOKEN` (fork, Dependabot) o passo é pulado e o CI não falha.
- NFR-1: nenhum teste roda duas vezes; o token nunca é impresso nem gravado.
- NFR-2: o AGP não muda; o quality gate não derruba o CI.

## Fora do escopo

Corrigir achados, mudar o quality gate ou configurar o site do SonarCloud.
