# Pilha

Status: draft · Confiança: alta · Versões em `gradle/libs.versions.toml`

| Área | Escolha |
|---|---|
| Linguagem | Kotlin 2.4.21, JDK 21 |
| Interface | Compose Multiplatform 1.12.2 |
| Banco | SQLite empacotado (androidx.sqlite 2.7.1) com SQLDelight 2.4.1 |
| PDF e OCR | PC: PDFBox 3.0.8 e Tesseract 5.5.3-1.5.14 (JavaCPP). Android: PDFium (`io.legere:pdfiumandroid` 2.0.3), sem OCR |
| Web | jsoup 1.21.2 e Readability4J 1.0.8 |
| Sincronização | TLS da JVM, Bouncy Castle 1.87, JmDNS 3.6.5, ZXing 3.5.4 |
| Android | AGP 9.4.0 (a mais nova que o IntelliJ IDEA 2026.3.1 importa) |
| Qualidade | Spotless 8.9.0 (ktlint 1.8.0), detekt 2.0.0-alpha.6, Kover 0.9.9 |
