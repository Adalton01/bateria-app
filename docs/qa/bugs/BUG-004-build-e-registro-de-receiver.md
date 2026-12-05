# BUG-004 — Lint encontrou escape inválido e flag de receiver dinâmico ausente

- **Título:** Configuração de SDK no Windows e registro dinâmico de receiver sem flag explícita.
- **Descrição:** Android Lint encontrou propriedade `sdk.dir` com escape inválido e registro dinâmico de receiver sem a flag exigida na API 33 ou inferior. O receiver de boot de manifesto é declarado separadamente como não exportado; broadcasts do sistema continuam permitidos.
- **Ambiente:** Windows, Android Lint com compileSdk 36.
- **Passos:** Executar `.\gradlew.bat lintDebug`.
- **Esperado:** Lint sem erros de configuração/registro de receiver.
- **Obtido:** Dois erros (`PropertyEscape`, `UnspecifiedRegisterReceiverFlag`).
- **Evidência:** Relatório original do Gradle produzido em `app/build/reports/` durante a execução de correção.
- **Gravidade/Prioridade:** Média / Alta.
- **Correção:** Escapes foram ajustados; receivers são registrados via `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)`.
- **Reteste:** `lintDebug` e `lintRelease` passaram na auditoria final com zero erros, avisos ou issues.
- **Situação:** Corrigido e retestado.
