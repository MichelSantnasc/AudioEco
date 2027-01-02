package br.com.michelsantnasc.audioeco;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

/** Widget da tela inicial: play/pause e estado, sem abrir o app. */
public class AudioWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context contexto, AppWidgetManager gerente, int[] ids) {
        for (int id : ids) {
            gerente.updateAppWidget(id, montar(contexto));
        }
    }

    static RemoteViews montar(Context contexto) {
        RemoteViews visao = new RemoteViews(contexto.getPackageName(), R.layout.widget);
        boolean tocando = AudioService.ouvindo;
        visao.setTextViewText(R.id.widget_botao, tocando ? (AudioService.mudo ? "🔇" : "🔊") : "▶");
        String estado = tocando
                ? (AudioService.nomePc.isEmpty()
                        ? "Procurando o PC..." : "Tocando: " + AudioService.nomePc)
                : "Toque para conectar";
        visao.setTextViewText(R.id.widget_estado, estado);
        String bateria = BluetoothBateria.texto(contexto);
        visao.setTextViewText(R.id.widget_bateria, bateria == null ? "" : bateria);
        visao.setViewVisibility(R.id.widget_bateria,
                bateria == null ? android.view.View.GONE : android.view.View.VISIBLE);

        Intent alternar = new Intent(contexto, AudioService.class)
                .setAction(AudioService.ACAO_ALTERNAR);
        PendingIntent pendente;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            pendente = PendingIntent.getForegroundService(
                    contexto, 7, alternar, PendingIntent.FLAG_IMMUTABLE);
        } else {
            pendente = PendingIntent.getService(
                    contexto, 7, alternar, PendingIntent.FLAG_IMMUTABLE);
        }
        visao.setOnClickPendingIntent(R.id.widget_botao, pendente);

        visao.setOnClickPendingIntent(R.id.widget_raiz, pendente);
        visao.setOnClickPendingIntent(R.id.widget_estado, pendente);
        Intent abrir = new Intent(contexto, MainActivity.class);
        visao.setOnClickPendingIntent(R.id.widget_bateria,
                PendingIntent.getActivity(contexto, 9, abrir,
                        PendingIntent.FLAG_IMMUTABLE));
        return visao;
    }

    /** Chamado pelo servico quando o estado muda. */
    public static void atualizar(Context contexto) {
        try {
            AppWidgetManager gerente = AppWidgetManager.getInstance(contexto);
            int[] ids = gerente.getAppWidgetIds(
                    new ComponentName(contexto, AudioWidget.class));
            for (int id : ids) {
                gerente.updateAppWidget(id, montar(contexto));
            }
        } catch (Exception ignored) {
        }
        try {
            RemotoWidget.atualizar(contexto);
            AcoesWidget.atualizar(contexto);
            EcoWidget.atualizar(contexto);
        } catch (Exception ignored) {
        }
    }

}
