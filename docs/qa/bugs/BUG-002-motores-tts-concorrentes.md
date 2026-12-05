# BUG-002 — Instâncias independentes de TextToSpeech podiam concorrer

- **Título:** Testes manuais e alertas de serviço podiam falar simultaneamente.
- **Descrição:** A Activity e o serviço mantinham instâncias próprias de TextToSpeech, sem uma fila compartilhada.
- **Ambiente:** Revisão do código Kotlin antes da correção.
- **Passos:** Com monitoramento ativo, iniciar um teste manual no instante em que o serviço enfileirasse um alerta.
- **Esperado:** Todos os pedidos devem passar por uma fila serial.
- **Obtido:** Cada instância controlava somente sua própria fila; não havia coordenação entre elas.
- **Evidência:** Instâncias distintas eram criadas na Activity e no serviço.
- **Gravidade/Prioridade:** Alta / Alta.
- **Correção:** Testes manuais passaram a ser encaminhados ao serviço; `SpeechPlaybackQueue` serializa os pedidos.
- **Reteste:** JUnit aprovou FIFO, bloqueio de segunda reprodução simultânea e limpeza da fila. UI instrumentada está registrada separadamente no relatório.
- **Situação:** Corrigido; áudio real ainda depende de aparelho.
