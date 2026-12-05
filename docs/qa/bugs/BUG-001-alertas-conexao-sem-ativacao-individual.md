# BUG-001 — Alertas de conexão sem ativação individual

- **Título:** Não era possível desativar somente conexão/desconexão.
- **Descrição:** As preferências e a interface anteriores permitiam ativar/desativar bateria fraca e carga completa, mas não os alertas de carregador.
- **Ambiente:** Auditoria estática do projeto Android, API alvo 36.
- **Passos:** Abrir a tela; procurar controles independentes para conexão e desconexão.
- **Esperado:** Cada alerta deve ter seu próprio controle, persistido independentemente.
- **Obtido:** Não havia controles nem flags persistentes para os dois alertas de carregador.
- **Evidência:** `AppSettings` e layout antes da correção não definiam os dois flags.
- **Gravidade/Prioridade:** Média / Alta.
- **Correção:** Adicionados `connectedEnabled`, `disconnectedEnabled`, controles por alerta e avaliação na máquina de estados.
- **Reteste:** Teste unitário de alerta desativado e persistência dos quatro flags passaram na suíte JUnit/Robolectric.
- **Situação:** Corrigido e retestado.
