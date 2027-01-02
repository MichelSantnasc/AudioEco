package br.com.michelsantnasc.audioeco;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

/** Widgets modernos: mudo + desconectar, com ou sem mouse. */
public class AcoesWidget extends AppWidgetProvider {

    public static class ComMouse extends AcoesWidget {
        @Override int layout() { return R.layout.widget_acoes_mouse; }
    }

    public static class SemMouse extends AcoesWidget {
        @Override int layout() { return R.layout.widget_acoes; }
    }

    int layout() { return R.layout.widget_acoes; }

    @Override
    public void onUpdate(Context contexto, AppWidgetManager gerente, int[] ids) {
        for (int id : ids) gerente.updateAppWidget(id, montar(contexto, layout()));
    }

    private PendingIntent servico(Context contexto, String acao, int codigo) {
        Intent intent = new Intent(contexto, AudioService.class).setAction(acao);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return PendingIntent.getForegroundService(
                    contexto, codigo, intent, PendingIntent.FLAG_IMMUTABLE);
        }
        return PendingIntent.getService(
                contexto, codigo, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    RemoteViews montar(Context contexto, int layout) {
        RemoteViews visao = new RemoteViews(contexto.getPackageName(), layout);
        boolean ouvindo = AudioService.ouvindo;
        visao.setTextViewText(R.id.wa_play, ouvindo ? "❚❚" : "▶");
        visao.setTextViewText(R.id.wa_estado, ouvindo
                ? (AudioService.nomePc.isEmpty()
                        ? "Procurando o PC..." : AudioService.nomePc)
                : "Offline");
        visao.setTextViewText(R.id.wa_mudo,
                AudioService.mudo ? "🔊 Desmutar" : "🔇 Mudo");
        visao.setTextViewText(R.id.wa_desconectar,
                ouvindo ? "Desconectar" : "Conectar");
        visao.setTextColor(R.id.wa_desconectar, ouvindo
                ? android.graphics.Color.rgb(248, 113, 113)
                : android.graphics.Color.rgb(52, 211, 153));
        visao.setOnClickPendingIntent(R.id.wa_play,
                servico(contexto, AudioService.ACAO_ALTERNAR, 21));
        visao.setOnClickPendingIntent(R.id.wa_mudo,
                servico(contexto, AudioService.ACAO_MUDO, 22));
        visao.setOnClickPendingIntent(R.id.wa_desconectar, servico(contexto,
                ouvindo ? AudioService.ACAO_PARAR : AudioService.ACAO_OUVIR, 23));
        if (layout == R.layout.widget_acoes_mouse) {
            visao.setOnClickPendingIntent(R.id.wa_mouse,
                    PendingIntent.getActivity(contexto, 24,
                            new Intent(contexto, ControleActivity.class),
                            PendingIntent.FLAG_IMMUTABLE));
        }
        return visao;
    }

    public static void atualizar(Context contexto) {
        try {
            AppWidgetManager gerente = AppWidgetManager.getInstance(contexto);
            for (int id : gerente.getAppWidgetIds(
                    new ComponentName(contexto, ComMouse.class))) {
                gerente.updateAppWidget(id,
                        new ComMouse().montar(contexto, R.layout.widget_acoes_mouse));
            }
            for (int id : gerente.getAppWidgetIds(
                    new ComponentName(contexto, SemMouse.class))) {
                gerente.updateAppWidget(id,
                        new SemMouse().montar(contexto, R.layout.widget_acoes));
            }
        } catch (Exception ignored) {
        }
    }
}
