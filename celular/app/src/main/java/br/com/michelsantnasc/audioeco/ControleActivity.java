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
import android.app.AlertDialog;
import android.widget.FrameLayout;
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
    private LinearLayout secaoTeclado;
    private LinearLayout secaoAtalhos;
    private String fixado;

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

        fixado = getSharedPreferences("audioeco", MODE_PRIVATE)
                .getString("remotoFixado", "teclado");

        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        Button hamburguer = new Button(this);
        hamburguer.setText("☰");
        hamburguer.setTextSize(22);
        hamburguer.setTextColor(TEXTO);
        hamburguer.setBackground(arredondado(CARTAO, dp(14)));
        LinearLayout.LayoutParams hambParams =
                new LinearLayout.LayoutParams(dp(52), dp(52));
        hambParams.rightMargin = dp(14);
        hamburguer.setLayoutParams(hambParams);
        hamburguer.setOnClickListener(v -> abrirMenu());
        topo.addView(hamburguer);

        TextView titulo = new TextView(this);
        titulo.setText("Remoto");
        titulo.setTextSize(28);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(TEXTO);
        topo.addView(titulo);
        tela.addView(topo);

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

        secaoTeclado = new LinearLayout(this);
        secaoTeclado.setOrientation(LinearLayout.VERTICAL);
        secaoTeclado.addView(rotulo("Teclado"));
        EditText campo = new EditText(this);
        campo.setHint("digite e envie pro PC");
        campo.setTextColor(TEXTO);
        campo.setHintTextColor(TEXTO_FRACO);
        campo.setBackground(arredondado(CARTAO, dp(16)));
        campo.setPadding(dp(16), dp(14), dp(16), dp(14));
        secaoTeclado.addView(campo);
        Button enviarTexto = botao("Enviar texto", "");
        enviarTexto.setOnClickListener(v -> {
            String texto = campo.getText().toString();
            if (!texto.isEmpty()) {
                enviar("texto " + texto);
                campo.setText("");
            }
        });
        secaoTeclado.addView(linha(enviarTexto));
        secaoTeclado.addView(linha(
                botao("Enter", "tecla ENTER"),
                botao("Apagar", "tecla APAGAR"),
                botao("Espaço", "tecla ESPACO"),
                botao("Esc", "tecla ESC")));
        secaoTeclado.addView(linha(
                botao("↑", "tecla CIMA"),
                botao("↓", "tecla BAIXO"),
                botao("←", "tecla ESQUERDA"),
                botao("→", "tecla DIREITA")));

        tela.addView(secaoTeclado);

        secaoAtalhos = new LinearLayout(this);
        secaoAtalhos.setOrientation(LinearLayout.VERTICAL);
        secaoAtalhos.addView(rotulo("Atalhos"));
        secaoAtalhos.addView(linha(
                botao("Tela cheia (F11)", "tecla F11"),
                botao("Trocar janela", "tecla ALT_TAB")));
        secaoAtalhos.addView(linha(
                botao("Abrir YouTube", "atalho youtube"),
                botao("Suspender PC", "atalho suspender")));
        Button desligar = botao("Desligar PC (30s)", "atalho desligar");
        desligar.setTextColor(Color.rgb(248, 113, 113));
        secaoAtalhos.addView(linha(desligar,
                botao("Cancelar desligar", "atalho cancelar_desligar")));

        tela.addView(secaoAtalhos);
        aplicarFixado();

        Button voltar = botao("Voltar", "");
        voltar.setBackground(arredondado(ESMERALDA, dp(16)));
        voltar.setOnClickListener(v -> finish());
        tela.addView(linha(voltar));

        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(tela);

        FrameLayout raiz = new FrameLayout(this);
        raiz.addView(rolagem);
        raiz.addView(pilulaInferior());
        setContentView(raiz);
    }

    private void aplicarFixado() {
        if (secaoTeclado != null) {
            secaoTeclado.setVisibility(
                    "teclado".equals(fixado) ? View.VISIBLE : View.GONE);
        }
        if (secaoAtalhos != null) {
            secaoAtalhos.setVisibility(
                    "atalhos".equals(fixado) ? View.VISIBLE : View.GONE);
        }
    }

    private void abrirMenu() {
        String[] opcoes = {
                "Teclado", "Atalhos",
                "Fixar teclado na tela", "Fixar atalhos na tela",
                "Não fixar nada"};
        new AlertDialog.Builder(this)
                .setTitle("Funções do Remoto")
                .setItems(opcoes, (dialogo, qual) -> {
                    if (qual == 0) fixado = "teclado";
                    else if (qual == 1) fixado = "atalhos";
                    else if (qual == 2) fixado = "teclado";
                    else if (qual == 3) fixado = "atalhos";
                    else fixado = "nada";
                    getSharedPreferences("audioeco", MODE_PRIVATE)
                            .edit().putString("remotoFixado", fixado).apply();
                    aplicarFixado();
                })
                .show();
    }

    private View pilulaInferior() {
        LinearLayout pilula = new LinearLayout(this);
        pilula.setOrientation(LinearLayout.HORIZONTAL);
        pilula.setBackground(arredondado(CARTAO, dp(28)));
        pilula.setPadding(dp(6), dp(6), dp(6), dp(6));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                dp(280), dp(64));
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        params.bottomMargin = dp(18);
        pilula.setLayoutParams(params);

        Button audio = new Button(this);
        audio.setText("Áudio");
        audio.setTextSize(16);
        audio.setAllCaps(false);
        audio.setTextColor(TEXTO_FRACO);
        audio.setBackground(arredondado(Color.TRANSPARENT, dp(22)));
        audio.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        audio.setOnClickListener(v -> finish());
        pilula.addView(audio);

        Button remoto = new Button(this);
        remoto.setText("Remoto");
        remoto.setTextSize(16);
        remoto.setAllCaps(false);
        remoto.setTextColor(Color.WHITE);
        GradientDrawable degrade = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {ESMERALDA, Color.rgb(37, 99, 235)});
        degrade.setCornerRadius(dp(22));
        remoto.setBackground(degrade);
        remoto.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        pilula.addView(remoto);
        return pilula;
    }
}
