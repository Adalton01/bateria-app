# BUG-008 — Conteúdo sem aplicação explícita dos insets do sistema

- **Título:** A tela não aplicava insets explícitos às barras do sistema em Android recente.
- **Descrição:** Com target SDK 36, a auditoria identificou que a Activity não ajustava o conteúdo às system bars e ao display cutout. Em Android 15/16, o comportamento edge-to-edge pode deixar conteúdo sob barras do sistema.
- **Ambiente:** Revisão da Activity e validação instrumental em AVD API 37.
- **Passos:** Abrir a tela principal em Android com edge-to-edge aplicado e verificar conteúdo junto às barras superior e inferior.
- **Resultado esperado:** Conteúdo e controles permanecem acessíveis fora das áreas ocupadas pelas barras do sistema.
- **Resultado obtido antes da correção:** Não havia listener aplicando os insets do sistema.
- **Evidência:** `MainActivity` agora aplica `systemBars()` e `displayCutout()`; o teste Espresso final passou. A inspeção visual posterior foi limitada por um diálogo de ANR do System UI no AVD.
- **Gravidade/Prioridade:** Média / Alta.
- **Correção:** Adicionado tratamento de insets preservando o padding original da raiz.
- **Reteste:** `connectedDebugAndroidTest` passou (1/1) em AVD API 37; confirmação visual em dispositivo físico permanece pendente.
- **Situação:** Corrigido e retestado por compilação e Espresso; validação física pendente.
