# BUG-005 — Switches duplicados sem ação na tela

- **Título:** Switches antigos de bateria fraca e carga completa apareciam além dos controles por linha.
- **Descrição:** A Activity já havia migrado para controles independentes nas quatro linhas, mas o XML ainda continha dois switches antigos sem listeners e sem sincronização.
- **Ambiente:** Inspeção visual e hierarquia UIAutomator no AVD Medium Phone API 37.
- **Passos:** Abrir a tela inicial e comparar switches de bateria fraca/carga completa com as linhas de configuração abaixo.
- **Esperado:** Um único controle ativo por alerta.
- **Obtido:** Controles superiores redundantes e decorativos, além das opções funcionais por linha.
- **Evidência:** Captura `evidencias/ui-avd-api37.png` e hierarquia UIAutomator obtida durante a auditoria.
- **Gravidade/Prioridade:** Média / Alta.
- **Correção:** Removidos os switches redundantes do layout; estado e edição permanecem nos controles de cada alerta.
- **Reteste:** Teste Espresso alternou os quatro switches por linha e validou as preferências.
- **Situação:** Corrigido e retestado em AVD.
