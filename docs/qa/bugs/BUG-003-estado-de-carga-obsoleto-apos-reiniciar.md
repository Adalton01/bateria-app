# BUG-003 — Estado físico obsoleto podia gerar aviso fantasma no reinício

- **Título:** Estado persistido de carregamento era tratado como transição real ao recriar o serviço.
- **Descrição:** A primeira leitura depois do restart podia ser comparada com `lastPlugged` persistido e gerar conexão/desconexão indevida.
- **Ambiente:** Revisão da lógica de restauração do serviço.
- **Passos:** Persistir estado conectado/desconectado, recriar serviço com estado físico diferente e observar a primeira leitura.
- **Esperado:** A primeira leitura deve estabelecer baseline, sem reproduzir transição ocorrida durante indisponibilidade.
- **Obtido:** O serviço restaurava `initialized=true` e podia interpretar a diferença como evento atual.
- **Evidência:** `restoreState()` restaurava o marcador `initialized`.
- **Gravidade/Prioridade:** Média / Alta.
- **Correção:** Serviço reinicia com `initialized=false`; os latches de alertas de limite continuam persistidos.
- **Reteste:** Testes unitários verificam baseline sem falso evento de carregador e não repetição dos latches de alerta baixo/100%.
- **Situação:** Corrigido e retestado em regra pura; reboot físico pendente.
