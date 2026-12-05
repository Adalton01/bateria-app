# BUG-006 — Estado FULL confundido com conexão física

- **Título:** `BATTERY_STATUS_FULL` era tratado como prova de carregador conectado.
- **Descrição:** O parser considerava carregado quando status era `FULL`, mesmo com `EXTRA_PLUGGED=0`. O AVD continuava reportando full ao simular unplug, então o estado conectado não mudava.
- **Ambiente:** Emulador Android API 37; simulação ADB `dumpsys battery unplug`.
- **Passos:** Manter bateria em 100%, simular unplug, depois variar o nível e observar o estado.
- **Esperado:** A conexão física deve vir de `EXTRA_PLUGGED`; um nível/estado full sem plug é desconectado.
- **Obtido:** A lógica anterior podia manter conectado e omitir a transição de desconexão.
- **Evidência:** `evidencias/avd-api37-battery-events.txt` (falha original) e `evidencias/avd-api37-battery-events-retest.txt` (reteste).
- **Gravidade/Prioridade:** Alta / Alta.
- **Correção:** Centralizado parsing em `BatteryReadingParser`; plug físico vem apenas de `EXTRA_PLUGGED`.
- **Reteste:** Teste unitário confirma 100% com `EXTRA_PLUGGED=0` como desconectado. No AVD, alternância AC 0→1 e 1→0 registrou `CONNECTED` e `DISCONNECTED`; o carregador físico continua pendente.
- **Situação:** Corrigido e retestado em regra e AVD simulado; validação física pendente.
