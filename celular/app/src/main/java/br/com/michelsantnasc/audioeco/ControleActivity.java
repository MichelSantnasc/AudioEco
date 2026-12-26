package br.com.michelsantnasc.audioeco;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

/** Controle do PC: touchpad, teclado e atalhos, pela mesma Wi-Fi. */
public class ControleActivity extends Activity {

    private static final int CARTAO = Color.rgb(21, 32, 54);
    private static final int TEXTO = Color.rgb(241, 245, 249);
    private static final int TEXTO_FRACO = Color.rgb(148, 163, 184);
    private static final int ESMERALDA = Color.rgb(16, 185, 129);
    private float densidade;
    private float ultimoX;
    private float ultimoY;
    private long inicioToque;
    private float distanciaToque;
    private boolean doisDedos;

    private int dp(int valor) {
        return (int) (valor * densidade);
    }

    private GradientDrawable arredondado(int cor, int raio) {
        GradientDrawable desenho = new GradientDrawable();
        desenho.setColor(cor);
        desenho.setCornerRadius(raio);
        return desenho;
    }

    private void enviar(String comando) {
        new Thread(() -> {
            try {
                InetAddress destino = AudioService.ipPc;
                if (destino == null) {
                    destino = InetAddress.getByName("255.255.255.255");
                }
                byte[] dados = ("AUDIO_PC_CMD " + comando).getBytes("UTF-8");
                DatagramSocket socket = new DatagramSocket();
                socket.setBroadcast(true);
                socket.send(new DatagramPacket(dados, dados.length, destino, 50004));
                socket.close();
            } catch (Exception ignored) {
            }
        }).start();
    }

    private Button botao(String texto, String comando) {
        Button b = new Button(this);
        b.setText(texto);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setTextColor(TEXTO);
        b.setBackground(arredondado(CARTAO, dp(16)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1f);
        p.leftMargin = dp(4);
        p.rightMargin = dp(4);
        p.bottomMargin = dp(8);
        b.setLayoutParams(p);
        b.setOnClickListener(v -> enviar(comando));
        return b;
    }

    private LinearLayout linha(Button... botoes) {
        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        for (Button b : botoes) linha.addView(b);
        return linha;
    }

    private TextView rotulo(String texto) {
        TextView t = new TextView(this);
        t.setText(texto);
        t.setTextSize(14);
        t.setTextColor(TEXTO_FRACO);
        t.setPadding(0, dp(14), 0, dp(8));
        return t;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        densidade = getResources().getDisplayMetrics().density;

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable fundo = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] {Color.rgb(15, 23, 42), Color.rgb(2, 6, 23)});
        tela.setBackground(fundo);
        tela.setPadding(dp(20), dp(20), dp(20), dp(20));

        TextView titulo = new TextView(this);
        titulo.setText("Controle do PC");
        titulo.setTextSize(28);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(TEXTO);
        tela.addView(titulo);

        TextView subtitulo = new TextView(this);
        subtitulo.setText("arraste pra mover o mouse, toque pra clicar,\n"
                + "dois dedos pra rolar a página");
        subtitulo.setTextSize(14);
        subtitulo.setTextColor(TEXTO_FRACO);
        subtitulo.setPadding(0, dp(4), 0, dp(16));
        tela.addView(subtitulo);

        View touchpad = new View(this);
        touchpad.setBackground(arredondado(CARTAO, dp(24)));
        LinearLayout.LayoutParams touchParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(300));
        touchpad.setLayoutParams(touchParams);
        touchpad.setOnTouchListener((v, evento) -> {
            switch (evento.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    ultimoX = evento.getX();
                    ultimoY = evento.getY();
                    inicioToque = System.currentTimeMillis();
                    distanciaToque = 0;
                    doisDedos = false;
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    doisDedos = true;
                    ultimoY = evento.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = evento.getX() - ultimoX;
                    float dy = evento.getY() - ultimoY;
                    distanciaToque += Math.abs(dx) + Math.abs(dy);
                    if (doisDedos || evento.getPointerCount() > 1) {
                        if (Math.abs(dy) > 2) {
                            enviar("rolagem " + (int) (dy * 4));
                        }
                    } else if (Math.abs(dx) + Math.abs(dy) > 1) {
                        enviar("mouse " + (int) (dx * 1.8f) + " " + (int) (dy * 1.8f));
                    }
                    ultimoX = evento.getX();
                    ultimoY = evento.getY();
                    return true;
                case MotionEvent.ACTION_UP:
                    long duracao = System.currentTimeMillis() - inicioToque;
                    if (!doisDedos && distanciaToque < dp(10)) {
                        enviar(duracao > 450 ? "clique_direito" : "clique");
                    }
                    return true;
                default:
                    return true;
            }
        });
        tela.addView(touchpad);

        tela.addView(linha(
                botao("Clique", "clique"),
                botao("Clique direito", "clique_direito")));

        tela.addView(rotulo("Teclado"));
        EditText campo = new EditText(this);
        campo.setHint("digite e envie pro PC");
        campo.setTextColor(TEXTO);
        campo.setHintTextColor(TEXTO_FRACO);
        campo.setBackground(arredondado(CARTAO, dp(16)));
        campo.setPadding(dp(16), dp(14), dp(16), dp(14));
        tela.addView(campo);
        Button enviarTexto = botao("Enviar texto", "");
        enviarTexto.setOnClickListener(v -> {
            String texto = campo.getText().toString();
            if (!texto.isEmpty()) {
                enviar("texto " + texto);
                campo.setText("");
            }
        });
        tela.addView(linha(enviarTexto));
        tela.addView(linha(
                botao("Enter", "tecla ENTER"),
                botao("Apagar", "tecla APAGAR"),
                botao("Espaço", "tecla ESPACO"),
                botao("Esc", "tecla ESC")));
        tela.addView(linha(
                botao("↑", "tecla CIMA"),
                botao("↓", "tecla BAIXO"),
                botao("←", "tecla ESQUERDA"),
                botao("→", "tecla DIREITA")));

        tela.addView(rotulo("Atalhos"));
        tela.addView(linha(
                botao("Tela cheia (F11)", "tecla F11"),
                botao("Trocar janela", "tecla ALT_TAB")));
        tela.addView(linha(
                botao("Abrir YouTube", "atalho youtube"),
                botao("Suspender PC", "atalho suspender")));
        Button desligar = botao("Desligar PC (30s)", "atalho desligar");
        desligar.setTextColor(Color.rgb(248, 113, 113));
        tela.addView(linha(desligar,
                botao("Cancelar desligar", "atalho cancelar_desligar")));

        Button voltar = botao("Voltar", "");
        voltar.setBackground(arredondado(ESMERALDA, dp(16)));
        voltar.setOnClickListener(v -> finish());
        tela.addView(linha(voltar));

        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(tela);
        setContentView(rolagem);
    }
}
