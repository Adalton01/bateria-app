# BUG-007 — Falha transitória de inicialização do TextToSpeech

- **Título:** Uma falha de inicialização do mecanismo podia deixar alertas enfileirados sem recuperação.
- **Descrição:** A auditoria identificou que uma inicialização malsucedida não tinha retry limitado nem tratamento temporal para callbacks ausentes. O AVD já havia registrado status `-1`, mas a causa dessa falha real não foi confirmada.
- **Ambiente:** Revisão do código Kotlin; JDK 17; AVD API 37 registrou anteriormente o status `-1`.
- **Passos:** Simular retorno de inicialização com erro, ausência de idioma `pt-BR`, erro de utterance ou ausência de callback; observar fila e liberação do mecanismo.
- **Resultado esperado:** Tentativas limitadas de recuperação, erro explícito ao esgotar as tentativas e processamento ordenado sem travamento da fila.
- **Resultado obtido antes da correção:** A falha podia encerrar o processamento sem retry ou timeout.
- **Evidência:** `SpeechManagerTest` passou nos casos de retry, esgotamento, idioma ausente, erro de utterance e timeout. A simulação usa engine falso e não reproduz falha de áudio real.
- **Gravidade/Prioridade:** Média / Alta.
- **Correção:** Adicionados retries limitados com backoff, timeout de inicialização e reprodução, reporte de indisponibilidade e continuidade controlada da fila.
- **Reteste:** 5 testes `SpeechManagerTest` passaram na execução final de `testDebugUnitTest`; resultado real do mecanismo/áudio continua pendente em aparelho.
- **Situação:** Corrigido e retestado com doubles; causa do status `-1` real não confirmada.
