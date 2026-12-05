# Estratégia de testes — Aviso de Bateria

## Objetivo e escopo

Verificar as regras de transição da bateria, configurações, fila de voz, integração Android, interface e limites ambientais. A prioridade é testar automaticamente regras determinísticas sem apresentar simulação como teste de hardware.

## Níveis

1. **Unitário:** JUnit valida `BatteryStateMachine`, `SpeechPlaybackQueue`, `SpeechManager` com engine/scheduler falsos, mensagens e extensões de configurações.
2. **Persistência local:** Robolectric valida defaults, limites e gravação/leitura de `SharedPreferences`.
3. **Instrumentado/UI:** AndroidX Test e Espresso verificam tela e interação com controles em dispositivo/emulador.
4. **Build/estático:** Gradle compila Debug e fontes Kotlin Release; Android Lint verifica recursos, manifesto e práticas Android.
5. **Integração de ciclo de vida:** AVD verifica receiver de boot e serviço em foreground; o resultado não substitui aparelho físico.
6. **Manual físico:** carregador, voz audível, tela bloqueada, economia do fabricante e reinicialização real.

## Técnicas aplicadas

- Particionamento: bateria abaixo/no/acima do limite; conectada/desconectada; alertas ativos/inativos.
- Valores-limite: limite selecionável 5–95%, repetição 1–5, níveis 0 e 100.
- Transições: primeira leitura, mudanças de carga, rearme por retorno acima do limite/abaixo de 100%.
- Negativos: percentuais inválidos, repetição fora do intervalo, inicialização TTS com erro, idioma indisponível, erro/timeout de utterance e permissão de notificações indisponível.
- Regressão: reexecutar toda a suíte unitária, Lint e build após correções.
- BDD: cenários em português usando Dado/Quando/Então.
- Exploratórios: roteiro documentado para tocar controles, variar estado e observar feedback.

## Critérios de status

- **Aprovado:** comando/teste executado e resultado observado atende ao esperado. O nível (unitário, emulador ou aparelho) deve ser citado.
- **Reprovado:** execução observada diverge do esperado e não foi corrigida/retestada.
- **Bloqueado:** o teste depende de recurso indisponível neste ambiente, como carregador ou reinicialização física.
- **Não executado:** previsto, mas ainda sem execução; não equivale a aprovação.

## Política de evidências

Somente relatórios reais de Gradle/ADB e capturas obtidas durante execução são evidência. Não há gravação/captura física disponível nesta etapa. Os relatórios reproduzíveis ficam em `app/build/reports/` e não são tratados como prova de uso em aparelho físico.

## Referências Android consultadas

- [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Foreground service launch restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Android 15 behavior changes](https://developer.android.com/about/versions/15/behavior-changes-15)
- [Notification runtime permission](https://developer.android.com/develop/ui/views/notifications/notification-permission)
