# Regras de ofuscacao do aplicativo Aviso de Bateria.
-keep class br.com.adalton.aviso.bateria.UpdateCheckWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
