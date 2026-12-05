# Cenários BDD

## Funcionalidade: Alertas de conexão

### Cenário: Avisar ao conectar o carregador

Dado que o monitoramento esteja ativo e o estado de carregamento seja desconectado
E o alerta de conexão esteja habilitado
Quando o sistema informar que o carregador foi conectado
Então o aplicativo deve enfileirar “Bateria conectada.”
E deve respeitar as repetições configuradas para esse alerta.

### Cenário: Avisar ao desconectar o carregador

Dado que o monitoramento esteja ativo e o estado esteja carregando
Quando o sistema informar a desconexão
Então o aplicativo deve enfileirar “Tomada desconectada.”
E broadcasts repetidos do mesmo estado não devem duplicar o aviso.

## Funcionalidade: Bateria fraca

### Cenário: Avisar ao atingir o limite

Dado que o monitoramento e o alerta de bateria fraca estejam ativos
E o limite esteja em 20%
Quando a bateria chegar a 20% ou ficar abaixo desse valor
Então o aplicativo deve reproduzir “Atenção! Bateria fraca. Conecte o carregador.”
E deve usar a quantidade de repetições configurada.

### Cenário: Rearmar após recuperar carga

Dado que o alerta de bateria fraca já tenha sido emitido
Quando a bateria subir acima do limite
E depois cair até o limite novamente
Então um novo alerta deve ser permitido.

## Funcionalidade: Carga completa

### Cenário: Avisar uma vez por ciclo

Dado que o monitoramento e o alerta de carga completa estejam ativos
E a bateria tenha estado abaixo de 100%
Quando chegar a 100% enquanto conectada
Então o aplicativo deve reproduzir “Atenção! Bateria totalmente carregada.”
E não deve repetir enquanto permanecer em 100%.

## Funcionalidade: Configurações e voz

### Cenário: Manter preferências independentes

Dado que cada alerta tenha seu próprio controle
Quando a repetição ou ativação de um alerta for alterada
Então os outros alertas devem manter os próprios valores
E a configuração deve permanecer salva após fechar e reabrir o aplicativo.

### Cenário: Serializar mensagens

Dado que uma mensagem esteja sendo reproduzida
Quando outro alerta for recebido
Então ele deve aguardar na fila
E as mensagens não devem ser reproduzidas simultaneamente.
