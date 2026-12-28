package br.com.michelsantnasc.audioeco;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

/** Orbe de audio: barras reagindo ao som, segurar enche o anel. */
public class OndaView extends View {

    public interface AoTocar {
        void tocar();
        void segurarCompleto();
    }

    private final Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] barras = new float[24];
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private float nivel;
    private boolean tocando;
    private float progressoSegurar;
    private long inicioSegurar;
    private AoTocar ouvinte;

    public OndaView(Context contexto) {
        super(contexto);
    }

    public void setOuvinte(AoTocar ouvinte) {
        this.ouvinte = ouvinte;
    }

    public void atualizar(float novoNivel, boolean estaTocando) {
        nivel = novoNivel;
        tocando = estaTocando;
        System.arraycopy(barras, 1, barras, 0, barras.length - 1);
        barras[barras.length - 1] = Math.min(1f, novoNivel * 1.6f);
        invalidate();
    }

    private final Runnable encher = new Runnable() {
        @Override
        public void run() {
            progressoSegurar = Math.min(1f,
                    (System.currentTimeMillis() - inicioSegurar) / 900f);
            invalidate();
            if (progressoSegurar >= 1f) {
                progressoSegurar = 0f;
                if (ouvinte != null) ouvinte.segurarCompleto();
                invalidate();
                return;
            }
            relogio.postDelayed(this, 16);
        }
    };

    @Override
    public boolean onTouchEvent(MotionEvent evento) {
        switch (evento.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                inicioSegurar = System.currentTimeMillis();
                relogio.postDelayed(encher, 250);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                relogio.removeCallbacks(encher);
                boolean foiToque = progressoSegurar == 0f
                        && System.currentTimeMillis() - inicioSegurar < 400;
                progressoSegurar = 0f;
                invalidate();
                if (foiToque && ouvinte != null) ouvinte.tocar();
                return true;
            default:
                return true;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float raio = Math.min(cx, cy) - 6f;

        // brilho reagindo ao audio
        float brilho = tocando ? 0.25f + nivel * 0.75f : 0.12f;
        pincel.setShader(new LinearGradient(
                cx - raio, cy - raio, cx + raio, cy + raio,
                new int[] {Color.rgb(16, 185, 129), Color.rgb(37, 99, 235)},
                null, Shader.TileMode.CLAMP));
        pincel.setAlpha((int) (90 + brilho * 140));
        pincel.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, raio, pincel);
        pincel.setShader(null);
        pincel.setAlpha(255);

        // barras da onda
        pincel.setColor(Color.WHITE);
        pincel.setStrokeCap(Paint.Cap.ROUND);
        float larguraUtil = raio * 1.35f;
        float passo = larguraUtil / barras.length;
        pincel.setStrokeWidth(passo * 0.55f);
        for (int i = 0; i < barras.length; i++) {
            float x = cx - larguraUtil / 2f + passo * (i + 0.5f);
            float altura = Math.max(6f, barras[i] * raio * 1.1f);
            if (!tocando) altura = 6f;
            canvas.drawLine(x, cy - altura / 2f, x, cy + altura / 2f, pincel);
        }

        // anel enchendo ao segurar
        if (progressoSegurar > 0f) {
            pincel.setStyle(Paint.Style.STROKE);
            pincel.setStrokeWidth(10f);
            pincel.setColor(Color.rgb(52, 211, 153));
            RectF arco = new RectF(cx - raio, cy - raio, cx + raio, cy + raio);
            canvas.drawArc(arco, -90f, progressoSegurar * 360f, false, pincel);
            pincel.setStyle(Paint.Style.FILL);
        }
    }
}
