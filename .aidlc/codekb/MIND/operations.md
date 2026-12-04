# Operação

Status: draft · Confiança: alta

| Comando | O que faz |
|---|---|
| `make run` | abre o app no desktop |
| `make check` | cabeçalhos, padrão visual, Spotless, detekt, testes, cobertura e builds |
| `make package` / `make install-deb` | gera (e instala) o `.deb` |
| `make android` | instala no aparelho ou emulador |

- CI (`.github/workflows/ci.yml`): Linux (qualidade, testes, `.deb` instalado e testado), Windows (testes e MSI), Android (APK de debug). Um push cancela a execução anterior do mesmo ramo.
- Release (`.github/workflows/release.yml`): uma tag `vX.Y.Z` igual a `mind.version` gera `mind_amd64.deb` e `MIND-Setup.msi`; o disparo manual monta os instaladores sem publicar. O comando `/release` prepara versão e tag.
- O app empacotado se confere com `--self-test <pasta fixtures>`.
