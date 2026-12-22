package br.com.michelsantnasc.audioeco;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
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

    private static RemoteViews montar(Context contexto) {
        RemoteViews visao = new RemoteViews(contexto.getPackageName(), R.layout.widget);
        boolean tocando = AudioService.ouvindo;
        visao.setImageViewBitmap(R.id.widget_anel, desenharAnel(tocando));
        String estado = tocando
                ? (AudioService.nomePc.isEmpty()
                        ? "Procurando o PC..." : "Tocando: " + AudioService.nomePc)
                : "Toque para ouvir o PC";
        visao.setTextViewText(R.id.widget_estado, estado);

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
        visao.setOnClickPendingIntent(R.id.widget_anel, pendente);

        Intent abrir = new Intent(contexto, MainActivity.class);
        visao.setOnClickPendingIntent(R.id.widget_estado,
                PendingIntent.getActivity(contexto, 8, abrir,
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
    }

    /** Anel de poeira verde->azul ao redor do play/pause, reagindo ao som. */
    private static Bitmap desenharAnel(boolean tocando) {
        int tamanho = 360;
        Bitmap bitmap = Bitmap.createBitmap(tamanho, tamanho, Bitmap.Config.ARGB_8888);
        Canvas tela = new Canvas(bitmap);
        Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG);
        float centro = tamanho / 2f;
        float raioBase = 118f;
        float tempo = System.currentTimeMillis() / 1000f;
        float[] historico = AudioService.historicoNivel;
        java.util.Random aleatorio = new java.util.Random(42);
        for (int i = 0; i < 900; i++) {
            float anguloBase = (float) (aleatorio.nextDouble() * Math.PI * 2);
            float desvio = (float) aleatorio.nextGaussian();
            float tam = 0.8f + aleatorio.nextFloat() * 2.2f;
            float velocidade = 0.5f + aleatorio.nextFloat();
            float angulo = anguloBase + tempo * 0.05f * velocidade;
            int indice = (int) (((angulo % (Math.PI * 2)) + Math.PI * 2)
                    / (Math.PI * 2) * historico.length) % historico.length;
            float forca = tocando ? Math.min(1f, historico[indice] * 1.8f) : 0f;
            float raio = raioBase + desvio * (14f + forca * 42f)
                    + (float) Math.sin(tempo * velocidade + i) * 4f;
            float x = centro + (float) Math.cos(angulo) * raio;
            float y = centro + (float) Math.sin(angulo) * raio;
            float fracao = (float) ((angulo % (Math.PI * 2)) / (Math.PI * 2));
            int r = (int) (16 + (37 - 16) * fracao);
            int g = (int) (185 + (99 - 185) * fracao);
            int b = (int) (129 + (235 - 129) * fracao);
            int alfa = tocando ? (int) (60 + 195 * Math.min(1f, 0.25f + forca)) : 55;
            pincel.setColor(Color.argb(alfa, r, g, b));
            tela.drawCircle(x, y, 2.2f * tam * (0.7f + forca * 0.8f), pincel);
        }
        // Botao no meio do anel.
        pincel.setColor(tocando ? Color.rgb(16, 185, 129) : Color.rgb(37, 99, 235));
        tela.drawCircle(centro, centro, 72f, pincel);
        pincel.setColor(Color.WHITE);
        if (tocando) {
            tela.drawRect(centro - 26, centro - 30, centro - 8, centro + 30, pincel);
            tela.drawRect(centro + 8, centro - 30, centro + 26, centro + 30, pincel);
        } else {
            Path triangulo = new Path();
            triangulo.moveTo(centro - 20, centro - 32);
            triangulo.lineTo(centro - 20, centro + 32);
            triangulo.lineTo(centro + 34, centro);
            triangulo.close();
            tela.drawPath(triangulo, pincel);
        }
        return bitmap;
    }
}
