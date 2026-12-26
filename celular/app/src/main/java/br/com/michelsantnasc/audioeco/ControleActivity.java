package br.com.michelsantnasc.audioeco;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Remoto: touchpad em tela cheia, teclado, atalhos e energia. */
public class ControleActivity extends Activity {

    private static final int CARTAO = Color.rgb(21, 32, 54);
    private static final int TEXTO = Color.rgb(241, 245, 249);
    private static final int TEXTO_FRACO = Color.rgb(148, 163, 184);
    private static final int ESMERALDA = Color.rgb(16, 185, 129);
    private static final int AZUL = Color.rgb(37, 99, 235);

    private float densidade;
    private final ExecutorService filaEnvio = Executors.newSingleThreadExecutor();
    private DatagramSocket socket;
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private float acumuloX;
    private float acumuloY;
    private boolean envioAgendado;
    private float ultimoX;
    private float ultimoY;
    private long inicioToque;
    private float distanciaToque;
    private boolean doisDedos;
    private LinearLayout painelTeclado;
    private EditText campoTexto;
    private LinearLayout painelMidia;
    private LinearLayout painelAtalhos;
    private LinearLayout gaveta;
    private View fundoGaveta;
    private TextView titulo;
    private FrameLayout touchpad;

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
        filaEnvio.execute(() -> {
            try {
                if (socket == null) {
                    socket = new DatagramSocket();
                    socket.setBroadcast(true);
                }
                InetAddress destino = AudioService.ipPc;
                if (destino == null) {
                    destino = InetAddress.getByName("255.255.255.255");
                }
                byte[] dados = ("AUDIO_PC_CMD " + comando).getBytes("UTF-8");
                socket.send(new DatagramPacket(dados, dados.length, destino, 50004));
            } catch (Exception ignored) {
            }
        });
    }

    /** Mouse: acumula o movimento e manda em lote a cada 16 ms. */
    private void moverMouse(float dx, float dy) {
        acumuloX += dx;
        acumuloY += dy;
        if (envioAgendado) return;
        envioAgendado = true;
        relogio.postDelayed(() -> {
            envioAgendado = false;
            int mx = (int) (acumuloX * 1.8f);
            int my = (int) (acumuloY * 1.8f);
            acumuloX = 0;
            acumuloY = 0;
            if (mx != 0 || my != 0) enviar("mouse " + mx + " " + my);
        }, 8);
    }

    private Button botao(String texto, String comando) {
        Button b = new Button(this);
        b.setText(texto);
        b.setTextSize(14);
        b.setPadding(0, 0, 0, 0);
        b.setSingleLine(true);
        b.setAllCaps(false);
        b.setTextColor(TEXTO);
        b.setBackground(arredondado(CARTAO, dp(14)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(50), 1f);
        p.leftMargin = dp(4);
        p.rightMargin = dp(4);
        p.bottomMargin = dp(8);
        b.setLayoutParams(p);
        if (comando != null) b.setOnClickListener(v -> enviar(comando));
        return b;
    }

    private LinearLayout linha(Button... botoes) {
        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        for (Button b : botoes) linha.addView(b);
        return linha;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        densidade = getResources().getDisplayMetrics().density;

        FrameLayout raiz = new FrameLayout(this);
        GradientDrawable fundo = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] {Color.rgb(15, 23, 42), Color.rgb(2, 6, 23)});
        raiz.setBackground(fundo);

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setPadding(dp(16), dp(16), dp(16), dp(96));

        // Barra de cima: hamburguer + titulo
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
        hamburguer.setOnClickListener(v -> {
            boolean mostrar = gaveta.getVisibility() != View.VISIBLE;
            gaveta.setVisibility(mostrar ? View.VISIBLE : View.GONE);
            if (fundoGaveta != null) {
                fundoGaveta.setVisibility(mostrar ? View.VISIBLE : View.GONE);
            }
        });
        topo.addView(hamburguer);
        titulo = new TextView(this);
        titulo.setText("Mouse e teclado");
        titulo.setTextSize(24);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(TEXTO);
        topo.addView(titulo);
        tela.addView(topo);

        // Touchpad grande com instrucoes
        touchpad = new FrameLayout(this);
        touchpad.setBackgroundColor(Color.rgb(5, 8, 16));
        LinearLayout.LayoutParams touchParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(560));
        touchParams.topMargin = dp(16);
        touchParams.bottomMargin = dp(12);
        touchpad.setLayoutParams(touchParams);
        TextView instrucoes = new TextView(this);
        instrucoes.setText("Use o toque para simular movimento do mouse:\n\n"
                + "Toque com um dedo para simular o\nclique com o botão esquerdo.\n\n"
                + "Toque longo para simular o\nclique com o botão direito.\n\n"
                + "Arraste dois dedos para rolar.");
        instrucoes.setTextSize(15);
        instrucoes.setTextColor(TEXTO_FRACO);
        instrucoes.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams instParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        instParams.gravity = Gravity.CENTER;
        instrucoes.setLayoutParams(instParams);
        touchpad.addView(instrucoes);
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
                        if (Math.abs(dy) > 2) enviar("rolagem " + (int) (dy * 4));
                    } else {
                        moverMouse(dx, dy);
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


        // Painel teclado (modificadores + campo)
        painelTeclado = new LinearLayout(this);
        painelTeclado.setOrientation(LinearLayout.VERTICAL);
        painelTeclado.addView(linha(
                botao("WIN", "tecla WIN"),
                botao("CTRL", "tecla CTRL"),
                botao("SHIFT", "tecla SHIFT"),
                botao("ALT", "tecla ALT"),
                botao("TAB", "tecla TAB")));
        EditText campo = new EditText(this);
        campoTexto = campo;
        campo.setHint("digite aqui, sai direto no PC");
        campo.setTextColor(TEXTO);
        campo.setHintTextColor(TEXTO_FRACO);
        campo.setBackground(arredondado(CARTAO, dp(14)));
        campo.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams campoParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        campoParams.bottomMargin = dp(8);
        campo.setLayoutParams(campoParams);
        painelTeclado.addView(campo);
        campo.addTextChangedListener(new android.text.TextWatcher() {
            private String antes = "";
            @Override public void beforeTextChanged(CharSequence t, int i, int c, int d) {
                antes = t.toString();
            }
            @Override public void onTextChanged(CharSequence t, int i, int a, int d) { }
            @Override public void afterTextChanged(android.text.Editable editavel) {
                String agora = editavel.toString();
                if (agora.length() > antes.length()
                        && agora.startsWith(antes)) {
                    enviar("texto " + agora.substring(antes.length()));
                } else if (agora.length() < antes.length()
                        && antes.startsWith(agora)) {
                    for (int i = 0; i < antes.length() - agora.length(); i++) {
                        enviar("tecla APAGAR");
                    }
                }
            }
        });
        painelTeclado.addView(linha(
                botao("Enter", "tecla ENTER"),
                botao("Apagar", "tecla APAGAR"),
                botao("Espaço", "tecla ESPACO"),
                botao("Esc", "tecla ESC")));
        painelTeclado.addView(linha(
                botao("↑", "tecla CIMA"),
                botao("↓", "tecla BAIXO"),
                botao("←", "tecla ESQUERDA"),
                botao("→", "tecla DIREITA")));
        painelTeclado.setVisibility(View.GONE);
        tela.addView(painelTeclado);

        // Painel midia
        painelMidia = new LinearLayout(this);
        painelMidia.setOrientation(LinearLayout.VERTICAL);
        painelMidia.addView(linha(
                botao("⏮", "tecla MIDIA_ANTERIOR"),
                botao("⏯", "tecla MIDIA_PLAY"),
                botao("⏭", "tecla MIDIA_PROXIMA"),
                botao("🔇", "tecla MIDIA_MUDO"),
                botao("🔊", "tecla MIDIA_VOLUME")));
        painelMidia.setVisibility(View.GONE);
        tela.addView(painelMidia);

        // Painel atalhos/energia
        painelAtalhos = new LinearLayout(this);
        painelAtalhos.setOrientation(LinearLayout.VERTICAL);
        painelAtalhos.addView(linha(
                botao("Tela cheia (F11)", "tecla F11"),
                botao("Trocar janela", "tecla ALT_TAB")));
        painelAtalhos.addView(linha(
                botao("Abrir YouTube", "atalho youtube"),
                botao("Suspender PC", "atalho suspender")));
        Button desligar = botao("Desligar PC (30s)", "atalho desligar");
        desligar.setTextColor(Color.rgb(248, 113, 113));
        painelAtalhos.addView(linha(desligar,
                botao("Cancelar desligar", "atalho cancelar_desligar")));
        painelAtalhos.setVisibility(View.GONE);
        tela.addView(painelAtalhos);

        // Barra de baixo: teclado | midia (igual referencia)
        LinearLayout barraBaixo = new LinearLayout(this);
        barraBaixo.setOrientation(LinearLayout.HORIZONTAL);
        barraBaixo.setBackground(arredondado(CARTAO, dp(20)));
        barraBaixo.setPadding(dp(6), dp(6), dp(6), dp(6));
        Button btnTeclado = botao("⌨ Teclado", null);
        btnTeclado.setOnClickListener(v -> {
            alternarPainel(painelTeclado);
            if (painelTeclado.getVisibility() == View.VISIBLE) {
                campoTexto.requestFocus();
                android.view.inputmethod.InputMethodManager teclado =
                        (android.view.inputmethod.InputMethodManager)
                                getSystemService(INPUT_METHOD_SERVICE);
                teclado.showSoftInput(campoTexto,
                        android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        });
        Button btnMidia = botao("♪ Mídia", null);
        btnMidia.setOnClickListener(v -> alternarPainel(painelMidia));
        barraBaixo.addView(btnTeclado);
        barraBaixo.addView(btnMidia);
        tela.addView(barraBaixo);

        ScrollView rolagem = new ScrollView(this);
        rolagem.addView(tela);
        raiz.addView(rolagem);

        // Gaveta lateral (hamburguer)
        gaveta = new LinearLayout(this);
        gaveta.setOrientation(LinearLayout.VERTICAL);
        gaveta.setBackgroundColor(Color.rgb(13, 20, 38));
        gaveta.setPadding(dp(20), dp(24), dp(20), dp(24));
        FrameLayout.LayoutParams gavetaParams = new FrameLayout.LayoutParams(
                dp(280), FrameLayout.LayoutParams.MATCH_PARENT);
        gaveta.setLayoutParams(gavetaParams);
        TextView nomePc = new TextView(this);
        nomePc.setText(AudioService.nomePc.isEmpty()
                ? "PC" : AudioService.nomePc);
        nomePc.setTextSize(22);
        nomePc.setTypeface(Typeface.DEFAULT_BOLD);
        nomePc.setTextColor(ESMERALDA);
        nomePc.setPadding(0, 0, 0, dp(20));
        gaveta.addView(nomePc);
        gaveta.addView(itemGaveta("🖱  Mouse e teclado", "Mouse e teclado", null));
        gaveta.addView(itemGaveta("⌨  Teclado", "Teclado", painelTeclado));
        gaveta.addView(itemGaveta("♪  Mídia", "Mídia", painelMidia));
        gaveta.addView(itemGaveta("⚡  Atalhos e energia", "Atalhos e energia",
                painelAtalhos));
        gaveta.setVisibility(View.GONE);
        View fundoGaveta = new View(this);
        fundoGaveta.setBackgroundColor(Color.argb(140, 0, 0, 0));
        fundoGaveta.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        fundoGaveta.setVisibility(View.GONE);
        fundoGaveta.setOnClickListener(v -> {
            gaveta.setVisibility(View.GONE);
            fundoGaveta.setVisibility(View.GONE);
        });
        raiz.addView(fundoGaveta);
        raiz.addView(gaveta);
        this.fundoGaveta = fundoGaveta;

        raiz.addView(pilulaInferior());
        setContentView(raiz);
    }

    private Button itemGaveta(String texto, String tituloNovo, View painel) {
        Button b = new Button(this);
        b.setText(texto);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextColor(TEXTO);
        b.setBackground(arredondado(Color.TRANSPARENT, dp(12)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        b.setLayoutParams(p);
        b.setOnClickListener(v -> {
            titulo.setText(tituloNovo);
            gaveta.setVisibility(View.GONE);
            if (fundoGaveta != null) fundoGaveta.setVisibility(View.GONE);
            painelTeclado.setVisibility(View.GONE);
            painelMidia.setVisibility(View.GONE);
            painelAtalhos.setVisibility(View.GONE);
            if (painel != null) painel.setVisibility(View.VISIBLE);
            ajustarTouchpad(painel != null);
        });
        return b;
    }

    private void alternarPainel(View painel) {
        boolean mostrar = painel.getVisibility() != View.VISIBLE;
        painelTeclado.setVisibility(View.GONE);
        painelMidia.setVisibility(View.GONE);
        painelAtalhos.setVisibility(View.GONE);
        if (mostrar) painel.setVisibility(View.VISIBLE);
        ajustarTouchpad(mostrar);
    }

    private void ajustarTouchpad(boolean painelAberto) {
        LinearLayout.LayoutParams p =
                (LinearLayout.LayoutParams) touchpad.getLayoutParams();
        p.height = dp(painelAberto ? 220 : 560);
        touchpad.setLayoutParams(p);
    }

    private View pilulaInferior() {
        LinearLayout pilula = new LinearLayout(this);
        pilula.setOrientation(LinearLayout.HORIZONTAL);
        pilula.setBackground(arredondado(CARTAO, 0));
        pilula.setPadding(dp(6), dp(6), dp(6), dp(6));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT, dp(56));
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        params.bottomMargin = 0;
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
                new int[] {ESMERALDA, AZUL});
        degrade.setCornerRadius(dp(22));
        remoto.setBackground(degrade);
        remoto.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        pilula.addView(remoto);
        return pilula;
    }

    @Override
    protected void onDestroy() {
        filaEnvio.shutdownNow();
        if (socket != null) socket.close();
        super.onDestroy();
    }
}
