package br.com.michelsantnasc.audioeco;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** Widget novo: play grande, estado, bateria e Remoto embaixo. */
public class EcoWidget extends AppWidgetProvider {

    private static RemoteViews montar(Context contexto) {
        RemoteViews visao = new RemoteViews(
                contexto.getPackageName(), R.layout.widget_novo);
        boolean ouvindo = AudioService.ouvindo;
        visao.setTextViewText(R.id.widget3_botao, ouvindo ? (AudioService.mudo ? "🔇" : "🔊") : "▶");
        visao.setTextViewText(R.id.widget3_estado, ouvindo
                ? (AudioService.nomePc.isEmpty()
                        ? "Conectando..." : AudioService.nomePc)
                : "Audio Eco");
        String bateria = BluetoothBateria.texto(contexto);
        visao.setTextViewText(R.id.widget3_bateria,
                bateria == null ? "" : bateria);
        visao.setViewVisibility(R.id.widget3_bateria,
                bateria == null ? android.view.View.GONE
                        : android.view.View.VISIBLE);
        Intent alternar = new Intent(contexto, AudioService.class)
                .setAction(AudioService.ACAO_ALTERNAR);
        PendingIntent pendente;
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            pendente = PendingIntent.getForegroundService(
                    contexto, 27, alternar, PendingIntent.FLAG_IMMUTABLE);
        } else {
            pendente = PendingIntent.getService(
                    contexto, 27, alternar, PendingIntent.FLAG_IMMUTABLE);
        }
        visao.setOnClickPendingIntent(R.id.widget3_botao, pendente);
        Intent abrirRemoto = new Intent(contexto, ControleActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        visao.setOnClickPendingIntent(R.id.widget3_mouse,
                PendingIntent.getActivity(contexto, 29, abrirRemoto,
                        PendingIntent.FLAG_IMMUTABLE));
        Intent abrirApp = new Intent(contexto, MainActivity.class);
        visao.setOnClickPendingIntent(R.id.widget3_estado,
                PendingIntent.getActivity(contexto, 31, abrirApp,
                        PendingIntent.FLAG_IMMUTABLE));
        visao.setOnClickPendingIntent(R.id.widget3_bateria,
                PendingIntent.getActivity(contexto, 33, abrirApp,
                        PendingIntent.FLAG_IMMUTABLE));
        return visao;
    }

    public static void atualizar(Context contexto) {
        AppWidgetManager gerente = AppWidgetManager.getInstance(contexto);
        int[] ids = gerente.getAppWidgetIds(
                new ComponentName(contexto, EcoWidget.class));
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
