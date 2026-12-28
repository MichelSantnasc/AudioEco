package br.com.michelsantnasc.audioeco;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

/** Orbe de pontinhos: procurando gira, tocando pulsa com o audio,
 *  pausado respira. Toque pausa/continua. */
public class OndaView extends View {

    public static final int PROCURANDO = 0;
    public static final int CONECTANDO = 1;
    public static final int TOCANDO = 2;
    public static final int PAUSADO = 3;

    public interface AoTocar {
        void tocar();
        void segurarCompleto();
    }

    private static final int PONTOS = 300;
    private final float[][] esfera = new float[PONTOS][3];
    private final Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private float nivel;
    private int estado = PROCURANDO;
    private float angulo;
    private boolean animando;
    private AoTocar ouvinte;

    public OndaView(Context contexto) {
        super(contexto);
        double dourado = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < PONTOS; i++) {
            double y = 1 - (i / (double) (PONTOS - 1)) * 2;
            double r = Math.sqrt(Math.max(0, 1 - y * y));
            double t = dourado * i;
            esfera[i][0] = (float) (Math.cos(t) * r);
            esfera[i][1] = (float) y;
            esfera[i][2] = (float) (Math.sin(t) * r);
        }
    }

    public void setOuvinte(AoTocar ouvinte) {
        this.ouvinte = ouvinte;
    }

    public void atualizar(float novoNivel, int novoEstado) {
        nivel = novoNivel;
        estado = novoEstado;
        if (!animando && getVisibility() == VISIBLE) {
            animando = true;
            relogio.post(quadro);
        }
    }

    private final Runnable quadro = new Runnable() {
        @Override
        public void run() {
            if (getVisibility() != VISIBLE || !isShown()) {
                animando = false;
                return;
            }
            angulo += estado == PROCURANDO ? 0.03f
                    : estado == CONECTANDO ? 0.02f : 0.008f;
            invalidate();
            relogio.postDelayed(this, 33);
        }
    };

    @Override
    protected void onDetachedFromWindow() {
        relogio.removeCallbacks(quadro);
        animando = false;
        super.onDetachedFromWindow();
    }

    private long inicioToque;

    @Override
    public boolean onTouchEvent(MotionEvent evento) {
        if (evento.getActionMasked() == MotionEvent.ACTION_DOWN) {
            inicioToque = System.currentTimeMillis();
            return true;
        }
        if (evento.getActionMasked() == MotionEvent.ACTION_UP) {
            if (System.currentTimeMillis() - inicioToque < 400
                    && ouvinte != null) {
                ouvinte.tocar();
            }
            return true;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float base = Math.min(cx, cy) - 8f;
        long agora = System.currentTimeMillis();
        float escala;
        switch (estado) {
            case TOCANDO:
                escala = 0.82f + Math.min(1f, nivel * 1.6f) * 0.18f;
                break;
            case PAUSADO:
                escala = 0.88f + (float) Math.sin(agora / 900.0) * 0.05f;
                break;
            default:
                escala = 0.9f;
        }
        float raio = base * escala;
        float cos = (float) Math.cos(angulo);
        float sen = (float) Math.sin(angulo);
        float varredura = (float) ((agora % 2400) / 2400.0) * 2f - 1f;

        for (int i = 0; i < PONTOS; i++) {
            float x = esfera[i][0];
            float y = esfera[i][1];
            float z = esfera[i][2];
            float rx = x * cos + z * sen;
            float rz = -x * sen + z * cos;
            float profundidade = (rz + 1f) / 2f;
            float px = cx + rx * raio;
            float py = cy + y * raio;
            float tamanho = 1.5f + profundidade * 3.2f;
            int alfa = (int) (50 + profundidade * 205);
            if (estado == PROCURANDO) {
                float perto = 1f - Math.min(1f,
                        Math.abs(rx - varredura) * 2.2f);
                alfa = (int) Math.min(255, alfa * (0.35f + perto));
                tamanho += perto * 2f;
            }
            pincel.setColor(estado == PAUSADO
                    ? Color.rgb(100, 116, 139)
                    : Color.rgb(52, 211, 153));
            pincel.setAlpha(alfa);
            pincel.setStyle(Paint.Style.FILL);
            canvas.drawCircle(px, py, tamanho, pincel);
        }
    }
}
