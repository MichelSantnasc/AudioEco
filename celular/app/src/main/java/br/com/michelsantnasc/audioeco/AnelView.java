package br.com.michelsantnasc.audioeco;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Botao principal moderno: anel ciano + play/pause no centro, sem bola. */
public class AnelView extends View {
    public static final int PROCURANDO = 0;
    public static final int CONECTANDO = 1;
    public static final int TOCANDO = 2;
    public static final int PAUSADO = 3;

    public interface AoTocar { void tocar(); void segurarCompleto(); }

    private final Paint tinta = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float nivel = 0f;
    private int estado = PROCURANDO;
    private AoTocar ouvinte;
    private long apertouEm = 0;

    public AnelView(Context contexto) {
        super(contexto);
        setClickable(true);
    }

    public void setOuvinte(AoTocar ouvinte) { this.ouvinte = ouvinte; }

    public void atualizar(float nivel, int estado) {
        this.nivel = nivel;
        this.estado = estado;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float raio = Math.min(cx, cy) - 6f;
        // fundo escuro redondo
        tinta.setStyle(Paint.Style.FILL);
        tinta.setColor(Color.rgb(8, 47, 73));
        canvas.drawCircle(cx, cy, raio, tinta);
        // trilho do anel
        float espessura = raio * 0.16f;
        tinta.setStyle(Paint.Style.STROKE);
        tinta.setStrokeWidth(espessura);
        tinta.setStrokeCap(Paint.Cap.ROUND);
        tinta.setColor(Color.rgb(12, 74, 110));
        RectF arco = new RectF(cx - raio + espessura, cy - raio + espessura,
                cx + raio - espessura, cy + raio - espessura);
        canvas.drawArc(arco, 0, 360, false, tinta);
        // arco ativo: nivel do som quando tocando, parcial nos outros
        float varredura;
        int cor;
        if (estado == TOCANDO) {
            varredura = 40 + Math.min(1f, nivel * 1.6f) * 300;
            cor = Color.rgb(34, 211, 238);
        } else if (estado == CONECTANDO || estado == PROCURANDO) {
            varredura = 110;
            cor = Color.rgb(56, 189, 248);
        } else {
            varredura = 0;
            cor = Color.rgb(100, 116, 139);
        }
        if (varredura > 0) {
            tinta.setColor(cor);
            canvas.drawArc(arco, -90, varredura, false, tinta);
        }
        // centro preto com play/pause
        tinta.setStyle(Paint.Style.FILL);
        tinta.setColor(Color.BLACK);
        canvas.drawCircle(cx, cy, raio * 0.52f, tinta);
        tinta.setColor(Color.WHITE);
        float u = raio * 0.16f;
        if (estado == TOCANDO || estado == CONECTANDO) {
            canvas.drawRoundRect(cx - u * 1.15f, cy - u * 1.5f,
                    cx - u * 0.35f, cy + u * 1.5f, u * 0.3f, u * 0.3f, tinta);
            canvas.drawRoundRect(cx + u * 0.35f, cy - u * 1.5f,
                    cx + u * 1.15f, cy + u * 1.5f, u * 0.3f, u * 0.3f, tinta);
        } else {
            android.graphics.Path play = new android.graphics.Path();
            play.moveTo(cx - u * 0.9f, cy - u * 1.5f);
            play.lineTo(cx - u * 0.9f, cy + u * 1.5f);
            play.lineTo(cx + u * 1.4f, cy);
            play.close();
            canvas.drawPath(play, tinta);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent evento) {
        if (evento.getAction() == MotionEvent.ACTION_DOWN) {
            apertouEm = System.currentTimeMillis();
            return true;
        }
        if (evento.getAction() == MotionEvent.ACTION_UP) {
            long segurou = System.currentTimeMillis() - apertouEm;
            if (ouvinte != null) {
                if (segurou > 900) ouvinte.segurarCompleto();
                else ouvinte.tocar();
            }
            performClick();
            return true;
        }
        return super.onTouchEvent(evento);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
