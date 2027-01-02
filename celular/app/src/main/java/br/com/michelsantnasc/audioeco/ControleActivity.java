package br.com.michelsantnasc.audioeco;

import android.content.Intent;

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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Remoto: touchpad em tela cheia, paineis por cima, sem barra fixa. */
public class ControleActivity extends Activity {

    private static final int CARTAO = Color.rgb(21, 32, 54);
    private static final int TEXTO = Color.rgb(241, 245, 249);
    private static final int TEXTO_FRACO = Color.rgb(148, 163, 184);
    private static final int ESMERALDA = Color.rgb(16, 185, 129);

    private float densidade;
    private DatagramSocket socket;
    private final ExecutorService filaEnvio = Executors.newSingleThreadExecutor();
    private final android.os.Handler relogio =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private float acumuloX;
    private float acumuloY;
    private boolean envioAgendado;
    private float restoX;
    private float restoY;
    private float ultimoX;
    private float ultimoY;
    private long inicioToque;
    private float distanciaToque;
    private boolean doisDedos;
    private boolean arrastando;
    private boolean prontoArrastar;
    private float inicioX;
    private float inicioY;
    private float rolagemTotal;
    private long inicioDoisDedos;
    private final android.os.Handler relogioArrasto =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable comecarArrasto;
    private LinearLayout painelTeclado;
    private LinearLayout painelAtalhos;
    private LinearLayout gaveta;
    private View fundoGaveta;
    private TextView titulo;
    private EditText campoTexto;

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
                socket.send(new DatagramPacket(
                        dados, dados.length, destino, 50004));
            } catch (Exception ignored) {
            }
        });
    }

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
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setPadding(0, 0, 0, 0);
        b.setTextColor(TEXTO);
        android.graphics.drawable.StateListDrawable estados =
                new android.graphics.drawable.StateListDrawable();
        estados.addState(new int[] {android.R.attr.state_pressed},
                arredondado(Color.rgb(37, 99, 235), dp(14)));
        estados.addState(new int[] {}, arredondado(CARTAO, dp(14)));
        b.setBackground(estados);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1f);
        p.leftMargin = dp(4);
        p.rightMargin = dp(4);
        p.bottomMargin = dp(8);
        b.setLayoutParams(p);
        if (comando != null) b.setOnClickListener(v -> {
            vibrar();
            enviar(comando);
        });
        return b;
    }

    private void vibrar() {
        android.os.Vibrator vibrador = (android.os.Vibrator)
                getSystemService(VIBRATOR_SERVICE);
        if (vibrador != null) {
            vibrador.vibrate(android.os.VibrationEffect
                    .createOneShot(18,
                            android.os.VibrationEffect.DEFAULT_AMPLITUDE));
        }
    }

    private LinearLayout linha(Button... botoes) {
        LinearLayout linha = new LinearLayout(this);
        linha.setOrientation(LinearLayout.HORIZONTAL);
        for (Button b : botoes) linha.addView(b);
        return linha;
    }

    private LinearLayout painel() {
        LinearLayout painel = new LinearLayout(this);
        painel.setOrientation(LinearLayout.VERTICAL);
        painel.setBackgroundColor(Color.rgb(13, 20, 38));
        painel.setPadding(dp(16), dp(16), dp(16), dp(8));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        p.gravity = Gravity.BOTTOM;
        p.bottomMargin = dp(56);
        painel.setLayoutParams(p);
        painel.setVisibility(View.GONE);
        return painel;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        densidade = getResources().getDisplayMetrics().density;

        FrameLayout raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.rgb(5, 8, 16));

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);

        // Barra de cima fina
        LinearLayout topo = new LinearLayout(this);
        topo.setOrientation(LinearLayout.HORIZONTAL);
        topo.setGravity(Gravity.CENTER_VERTICAL);
        topo.setBackgroundColor(Color.rgb(13, 20, 38));
        topo.setPadding(dp(8), dp(8), dp(16), dp(8));
        Button hamburguer = new Button(this);
        hamburguer.setText("☰");
        hamburguer.setTextSize(22);
        hamburguer.setTextColor(TEXTO);
        hamburguer.setBackground(arredondado(Color.TRANSPARENT, dp(12)));
        hamburguer.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        hamburguer.setOnClickListener(v -> mostrarGaveta(
                gaveta.getVisibility() != View.VISIBLE));
        topo.addView(hamburguer);
        titulo = new TextView(this);
        titulo.setText("Mouse e teclado");
        titulo.setTextSize(21);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(TEXTO);
        topo.addView(titulo);
        tela.addView(topo);

        // Touchpad ocupando todo o resto
        FrameLayout touchpad = new FrameLayout(this);
        touchpad.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        TextView instrucoes = new TextView(this);
        instrucoes.setText("Use o toque para simular movimento do mouse:\n\n"
                + "Toque com um dedo para simular o\nclique com o botão esquerdo.\n\n"
                + "Dois dedos parados para simular o\nclique com o botão direito.\n\n"
                + "Segure um instante e arraste para\nsegurar e arrastar (barra, janela).\n\n"
                + "Arraste dois dedos para rolar.");
        instrucoes.setTextSize(16);
        instrucoes.setTextColor(TEXTO_FRACO);
        instrucoes.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams instParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        instParams.gravity = Gravity.CENTER;
        instrucoes.setLayoutParams(instParams);
        touchpad.addView(instrucoes);
        touchpad.setOnTouchListener((v, evento) -> {
            switch (evento.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    ultimoX = evento.getX();
                    ultimoY = evento.getY();
                    inicioX = evento.getX();
                    inicioY = evento.getY();
                    inicioToque = System.currentTimeMillis();
                    distanciaToque = 0;
                    doisDedos = false;
                    arrastando = false;
                    prontoArrastar = false;
                    comecarArrasto = () -> {
                        if (distanciaToque < dp(14)) {
                            prontoArrastar = true;
                            vibrar();
                        }
                    };
                    relogioArrasto.postDelayed(comecarArrasto, 380);
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    doisDedos = true;
                    rolagemTotal = 0;
                    inicioDoisDedos = System.currentTimeMillis();
                    ultimoY = evento.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = evento.getX() - ultimoX;
                    float dy = evento.getY() - ultimoY;
                    distanciaToque = Math.max(distanciaToque,
                            Math.abs(evento.getX() - inicioX)
                                    + Math.abs(evento.getY() - inicioY));
                    if (doisDedos || evento.getPointerCount() > 1) {
                        rolagemTotal += Math.abs(dy);
                        if (Math.abs(dy) > 2) enviar("rolagem " + (int) (dy * 4));
                    } else {
                        if (prontoArrastar && !arrastando) {
                            arrastando = true;
                            enviar("clique_segurar");
                        }
                        moverMouse(dx, dy);
                    }
                    ultimoX = evento.getX();
                    ultimoY = evento.getY();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (comecarArrasto != null) {
                        relogioArrasto.removeCallbacks(comecarArrasto);
                    }
                    long duracao = System.currentTimeMillis() - inicioToque;
                    if (arrastando) {
                        enviar("clique_soltar");
                        arrastando = false;
                    } else if (doisDedos && rolagemTotal < dp(12)
                            && System.currentTimeMillis() - inicioDoisDedos < 600
                            && evento.getActionMasked()
                                    == MotionEvent.ACTION_UP) {
                        vibrar();
                        enviar("clique_direito");
                    } else if (!doisDedos && distanciaToque < dp(10)
                            && evento.getActionMasked()
                                    == MotionEvent.ACTION_UP) {
                        enviar("clique");
                    }
                    return true;
                default:
                    return true;
            }
        });
        // Botao flutuante de clique direito, arrastavel e transparente.
        TextView botaoDireito = new TextView(this);
        botaoDireito.setText("R");
        botaoDireito.setTextSize(20);
        botaoDireito.setTypeface(Typeface.DEFAULT_BOLD);
        botaoDireito.setTextColor(Color.WHITE);
        botaoDireito.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable fundoDireito =
                new android.graphics.drawable.GradientDrawable();
        fundoDireito.setShape(
                android.graphics.drawable.GradientDrawable.OVAL);
        fundoDireito.setColor(Color.argb(110, 37, 99, 235));
        fundoDireito.setStroke(dp(1), Color.argb(160, 255, 255, 255));
        botaoDireito.setBackground(fundoDireito);
        FrameLayout.LayoutParams direitoParams =
                new FrameLayout.LayoutParams(dp(58), dp(58));
        direitoParams.gravity = Gravity.BOTTOM | Gravity.END;
        direitoParams.rightMargin = dp(18);
        direitoParams.bottomMargin = dp(18);
        botaoDireito.setLayoutParams(direitoParams);
        botaoDireito.setOnTouchListener(new View.OnTouchListener() {
            private float toqueX;
            private float toqueY;
            private float inicioBotaoX;
            private float inicioBotaoY;
            @Override
            public boolean onTouch(View v, MotionEvent evento) {
                switch (evento.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        toqueX = evento.getRawX();
                        toqueY = evento.getRawY();
                        inicioBotaoX = v.getX();
                        inicioBotaoY = v.getY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float novoX = inicioBotaoX
                                + evento.getRawX() - toqueX;
                        float novoY = inicioBotaoY
                                + evento.getRawY() - toqueY;
                        novoX = Math.max(0, Math.min(novoX,
                                touchpad.getWidth() - v.getWidth()));
                        novoY = Math.max(0, Math.min(novoY,
                                touchpad.getHeight() - v.getHeight()));
                        v.setX(novoX);
                        v.setY(novoY);
                        return true;
                    case MotionEvent.ACTION_UP:
                        float andou = Math.abs(evento.getRawX() - toqueX)
                                + Math.abs(evento.getRawY() - toqueY);
                        if (andou < dp(12)) {
                            vibrar();
                            enviar("clique_direito");
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
        touchpad.addView(botaoDireito);
        tela.addView(touchpad);

        // Barra de baixo fina: teclado | midia | voltar
        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setBackgroundColor(Color.rgb(13, 20, 38));
        barra.setPadding(dp(8), dp(4), dp(8), dp(4));
        Button btnTeclado = botao("⌨  Teclado", null);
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
        Button btnAtalhos = botao("⚡  Atalhos", null);
        btnAtalhos.setOnClickListener(v -> alternarPainel(painelAtalhos));
        Button btnVoltar = botao("Áudio", null);
        btnVoltar.setTextColor(ESMERALDA);
        btnVoltar.setOnClickListener(v -> {
            // Vindo do widget nao tem tela atras: abrir o Audio de verdade
            // em vez de so voltar (caia na tela inicial do celular).
            Intent audio = new Intent(this, MainActivity.class);
            audio.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(audio);
            finish();
        });
        barra.addView(btnTeclado);
        barra.addView(btnAtalhos);
        barra.addView(btnVoltar);
        tela.addView(barra);
        raiz.addView(tela);

        // Painel teclado (sobe por cima, sem encolher o mouse)
        painelTeclado = painel();
        painelTeclado.addView(linha(
                botao("WIN", "tecla WIN"),
                botao("CTRL", "tecla CTRL"),
                botao("SHIFT", "tecla SHIFT"),
                botao("ALT", "tecla ALT"),
                botao("TAB", "tecla TAB")));
        campoTexto = new EditText(this);
        campoTexto.setHint("digite aqui, sai direto no PC");
        campoTexto.setTextColor(TEXTO);
        campoTexto.setHintTextColor(TEXTO_FRACO);
        campoTexto.setBackground(arredondado(CARTAO, dp(14)));
        campoTexto.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams campoParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        campoParams.bottomMargin = dp(8);
        campoTexto.setLayoutParams(campoParams);
        campoTexto.addTextChangedListener(new android.text.TextWatcher() {
            private String antes = "";
            @Override public void beforeTextChanged(CharSequence t, int i, int c, int d) {
                antes = t.toString();
            }
            @Override public void onTextChanged(CharSequence t, int i, int a, int d) { }
            @Override public void afterTextChanged(android.text.Editable e) {
                String agora = e.toString();
                if (agora.length() > antes.length() && agora.startsWith(antes)) {
                    enviar("texto " + agora.substring(antes.length()));
                } else if (agora.length() < antes.length()
                        && antes.startsWith(agora)) {
                    for (int i = 0; i < antes.length() - agora.length(); i++) {
                        enviar("tecla APAGAR");
                    }
                }
            }
        });
        painelTeclado.addView(campoTexto);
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
        raiz.addView(painelTeclado);


        painelAtalhos = painel();
        painelAtalhos.addView(linha(
                botao("Vídeo tela cheia", "tecla F"),
                botao("Trocar janela", "tecla ALT_TAB")));
        painelAtalhos.addView(linha(
                botao("Bloquear PC", "atalho bloquear"),
                botao("Abrir YouTube", "atalho youtube")));
        painelAtalhos.addView(linha(
                botao("☀ Brilho −", "atalho brilho_menos"),
                botao("☀ Brilho +", "atalho brilho_mais")));
        painelAtalhos.addView(linha(
                botao("Suspender PC", "atalho suspender"),
                botaoCancelarDesligar()));
        Button desligar = botao("Desligar PC (30s)", null);
        desligar.setOnClickListener(v -> {
            enviar("atalho desligar");
            contagemDesligar(desligar);
        });
        desligar.setTextColor(Color.rgb(248, 113, 113));
        Button ligar = botao("Segure pra ligar o PC", null);
        ligar.setTextColor(ESMERALDA);
        ligar.setOnTouchListener(new View.OnTouchListener() {
            private final android.os.Handler relogio =
                    new android.os.Handler(android.os.Looper.getMainLooper());
            private long inicio;
            private Runnable encher;
            @Override
            public boolean onTouch(View v, android.view.MotionEvent evento) {
                if (evento.getActionMasked()
                        == android.view.MotionEvent.ACTION_DOWN) {
                    inicio = System.currentTimeMillis();
                    encher = new Runnable() {
                        @Override
                        public void run() {
                            float progresso = Math.min(1f,
                                    (System.currentTimeMillis() - inicio)
                                            / 1200f);
                            android.graphics.drawable.ClipDrawable cheio =
                                    new android.graphics.drawable.ClipDrawable(
                                            arredondado(ESMERALDA, dp(14)),
                                            android.view.Gravity.START,
                                            android.graphics.drawable.ClipDrawable
                                                    .HORIZONTAL);
                            cheio.setLevel((int) (progresso * 10000));
                            ligar.setBackground(new android.graphics.drawable
                                    .LayerDrawable(new android.graphics.drawable
                                            .Drawable[] {
                                            arredondado(CARTAO, dp(14)),
                                            cheio}));
                            ligar.setTextColor(progresso > 0.5f
                                    ? Color.WHITE : ESMERALDA);
                            if (progresso >= 1f) {
                                ligar.setText("Chamando o PC...");
                                ligarPc();
                                relogio.postDelayed(() -> {
                                    ligar.setBackground(
                                            arredondado(CARTAO, dp(14)));
                                    ligar.setTextColor(ESMERALDA);
                                    ligar.setText("Segure pra ligar o PC");
                                }, 2000);
                                return;
                            }
                            relogio.postDelayed(this, 16);
                        }
                    };
                    relogio.post(encher);
                    return true;
                }
                if (evento.getActionMasked()
                        == android.view.MotionEvent.ACTION_UP
                        || evento.getActionMasked()
                        == android.view.MotionEvent.ACTION_CANCEL) {
                    if (encher != null) relogio.removeCallbacks(encher);
                    ligar.setBackground(arredondado(CARTAO, dp(14)));
                    ligar.setTextColor(ESMERALDA);
                    ligar.setText("Segure pra ligar o PC");
                    return true;
                }
                return true;
            }
        });
        painelAtalhos.addView(linha(desligar, ligar));
        raiz.addView(painelAtalhos);

        // Gaveta + fundo que fecha ao tocar fora
        fundoGaveta = new View(this);
        fundoGaveta.setBackgroundColor(Color.argb(140, 0, 0, 0));
        fundoGaveta.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        fundoGaveta.setVisibility(View.GONE);
        fundoGaveta.setOnClickListener(v -> mostrarGaveta(false));
        raiz.addView(fundoGaveta);

        gaveta = new LinearLayout(this);
        gaveta.setOrientation(LinearLayout.VERTICAL);
        gaveta.setBackgroundColor(Color.rgb(13, 20, 38));
        gaveta.setPadding(dp(20), dp(24), dp(20), dp(24));
        gaveta.setLayoutParams(new FrameLayout.LayoutParams(
                dp(280), FrameLayout.LayoutParams.MATCH_PARENT));
        TextView nomePc = new TextView(this);
        nomePc.setText(AudioService.nomePc.isEmpty() ? "PC" : AudioService.nomePc);
        nomePc.setTextSize(22);
        nomePc.setTypeface(Typeface.DEFAULT_BOLD);
        nomePc.setTextColor(ESMERALDA);
        nomePc.setPadding(0, 0, 0, dp(20));
        gaveta.addView(nomePc);
        gaveta.addView(itemGaveta("🖱  Mouse e teclado", "Mouse e teclado", null));
        gaveta.addView(itemGaveta("⌨  Teclado", "Teclado", painelTeclado));
        gaveta.addView(itemGaveta("⚡  Atalhos e energia", "Atalhos e energia",
                painelAtalhos));
        gaveta.setVisibility(View.GONE);
        raiz.addView(gaveta);

        setContentView(raiz);
    }

    private final android.os.Handler relogioContagem =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable contagemAtual;

    private Button botaoCancelarDesligar() {
        Button b = botao("Cancelar desligar", null);
        b.setOnClickListener(v -> {
            enviar("atalho cancelar_desligar");
            if (contagemAtual != null) {
                relogioContagem.removeCallbacks(contagemAtual);
                contagemAtual = null;
            }
        });
        return b;
    }

    private void contagemDesligar(Button botaoDesligar) {
        if (contagemAtual != null) {
            relogioContagem.removeCallbacks(contagemAtual);
        }
        final int[] restante = {30};
        botaoDesligar.setText("Desligando em 30s...");
        contagemAtual = new Runnable() {
            @Override
            public void run() {
                restante[0]--;
                if (restante[0] <= 0) {
                    botaoDesligar.setText("Desligar PC (30s)");
                    contagemAtual = null;
                    return;
                }
                botaoDesligar.setText("Desligando em " + restante[0] + "s...");
                relogioContagem.postDelayed(this, 1000);
            }
        };
        relogioContagem.postDelayed(contagemAtual, 1000);
    }

    private void ligarPc() {
        String mac = getSharedPreferences("audioeco", MODE_PRIVATE)
                .getString("macPc", "");
        if (mac.length() != 12) {
            android.widget.Toast.makeText(this,
                    "Conecta no PC uma vez pra eu guardar o endereço dele",
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        new Thread(() -> {
            try {
                byte[] pacote = new byte[102];
                for (int i = 0; i < 6; i++) pacote[i] = (byte) 0xFF;
                for (int r = 0; r < 16; r++) {
                    for (int i = 0; i < 6; i++) {
                        pacote[6 + r * 6 + i] = (byte) Integer.parseInt(
                                mac.substring(i * 2, i * 2 + 2), 16);
                    }
                }
                DatagramSocket s = new DatagramSocket();
                s.setBroadcast(true);
                InetAddress destino =
                        InetAddress.getByName("255.255.255.255");
                for (int i = 0; i < 3; i++) {
                    s.send(new DatagramPacket(
                            pacote, pacote.length, destino, 9));
                    Thread.sleep(200);
                }
                s.close();
            } catch (Exception ignored) {
            }
        }).start();
        android.widget.Toast.makeText(this, "Chamando o PC...",
                android.widget.Toast.LENGTH_SHORT).show();
    }

    private void mostrarGaveta(boolean mostrar) {
        gaveta.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        fundoGaveta.setVisibility(mostrar ? View.VISIBLE : View.GONE);
    }

    private Button itemGaveta(String texto, String tituloNovo, View painel) {
        Button b = new Button(this);
        b.setText(texto);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextColor(TEXTO);
        b.setBackground(arredondado(Color.TRANSPARENT, dp(12)));
        b.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        b.setOnClickListener(v -> {
            titulo.setText(tituloNovo);
            mostrarGaveta(false);
            painelTeclado.setVisibility(View.GONE);
            painelAtalhos.setVisibility(View.GONE);
            if (painel != null) painel.setVisibility(View.VISIBLE);
        });
        return b;
    }

    private void alternarPainel(View painel) {
        boolean mostrar = painel.getVisibility() != View.VISIBLE;
        painelTeclado.setVisibility(View.GONE);
        painelAtalhos.setVisibility(View.GONE);
        if (mostrar) painel.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        filaEnvio.shutdownNow();
        if (socket != null) socket.close();
        super.onDestroy();
    }
}
