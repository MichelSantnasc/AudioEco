package br.com.michelsantnasc.audioeco;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Widget audio + mouse: esquerda toca/pausa, direita abre o Remoto. */
public class RemotoWidget extends AppWidgetProvider {

    private static RemoteViews montar(Context contexto) {
        RemoteViews visao = new RemoteViews(
                contexto.getPackageName(), R.layout.widget_remoto);
        boolean ouvindo = AudioService.ouvindo;
        visao.setTextViewText(R.id.widget2_botao, ouvindo ? (AudioService.mudo ? "🔇" : "🔊") : "▶");
        visao.setTextViewText(R.id.widget2_estado, ouvindo
                ? (AudioService.nomePc.isEmpty()
                        ? "Conectando..." : "Tocando: " + AudioService.nomePc)
                : "Toque para conectar");
        String bateria = BluetoothBateria.texto(contexto);
        visao.setTextViewText(R.id.widget2_bateria,
                bateria == null ? "" : bateria);
        visao.setViewVisibility(R.id.widget2_bateria,
                bateria == null ? android.view.View.GONE
                        : android.view.View.VISIBLE);
        Intent alternar = new Intent(contexto, AudioService.class)
                .setAction(AudioService.ACAO_ALTERNAR);
        PendingIntent pendente;
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            pendente = PendingIntent.getForegroundService(
                    contexto, 17, alternar, PendingIntent.FLAG_IMMUTABLE);
        } else {
            pendente = PendingIntent.getService(
                    contexto, 17, alternar, PendingIntent.FLAG_IMMUTABLE);
        }
        visao.setOnClickPendingIntent(R.id.widget2_botao, pendente);
        visao.setOnClickPendingIntent(R.id.widget2_estado, pendente);
        Intent abrirRemoto = new Intent(contexto, ControleActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        visao.setOnClickPendingIntent(R.id.widget2_mouse,
                PendingIntent.getActivity(contexto, 19, abrirRemoto,
                        PendingIntent.FLAG_IMMUTABLE));
        Intent abrirApp = new Intent(contexto, MainActivity.class);
        visao.setOnClickPendingIntent(R.id.widget2_bateria,
                PendingIntent.getActivity(contexto, 21, abrirApp,
                        PendingIntent.FLAG_IMMUTABLE));
        return visao;
    }

    public static void atualizar(Context contexto) {
        AppWidgetManager gerente = AppWidgetManager.getInstance(contexto);
        int[] ids = gerente.getAppWidgetIds(
                new ComponentName(contexto, RemotoWidget.class));
        for (int id : ids) {
            gerente.updateAppWidget(id, montar(contexto));
        }
    }

    @Override
    public void onUpdate(Context contexto, AppWidgetManager gerente,
                         int[] ids) {
        for (int id : ids) {
            gerente.updateAppWidget(id, montar(contexto));
        }
    }
}
