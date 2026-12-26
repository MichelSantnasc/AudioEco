package br.com.michelsantnasc.audioeco;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Audio Eco: uma tela so, escura e simples.
 * Botao redondo grande (ouvir/parar), nome do PC, barrinha do som,
 * volume e qualidade. Sem microfone: ficou so o audio do PC.
 */
public class MainActivity extends Activity {

    private static final int FUNDO = Color.rgb(11, 18, 32);        // slate quase preto
    private static final int CARTAO = Color.rgb(21, 32, 54);
    private static final int TEXTO = Color.rgb(241, 245, 249);
    private static final int TEXTO_FRACO = Color.rgb(148, 163, 184);
    private static final int ESMERALDA = Color.rgb(16, 185, 129);
    private static final int AZUL = Color.rgb(37, 99, 235);
    private static final int AMBAR = Color.rgb(245, 158, 11);

    private TextView estado;
    private TextView detalhe;
    private Button botaoPrincipal;
    private View barraSom;
    private Button botaoBluetooth;
    private Button botaoPausar;
    private final Button[] botoesQualidade = new Button[4];
    private static final String[] QUALIDADES = {"auto", "alta", "media", "baixa"};
    private static final String[] ROTULOS = {"Auto", "Alta", "Média", "Baixa"};
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private float densidade;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (android.os.Build.VERSION.SDK_INT >= 31
                && checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[] {"android.permission.BLUETOOTH_CONNECT"}, 8);
        }
        densidade = getResources().getDisplayMetrics().density;
        int margem = dp(24);

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable fundo = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] {Color.rgb(15, 23, 42), Color.rgb(2, 6, 23)});
        tela.setBackground(fundo);
        tela.setPadding(margem, margem, margem, margem);

        LinearLayout logo = new LinearLayout(this);
        logo.setOrientation(LinearLayout.HORIZONTAL);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(arredondado(CARTAO, dp(20)));
        LinearLayout.LayoutParams logoParams =
                new LinearLayout.LayoutParams(dp(72), dp(72));
        logoParams.bottomMargin = dp(16);
        logo.setLayoutParams(logoParams);
        int[] alturas = {dp(18), dp(34), dp(24)};
        int[] coresLogo = {ESMERALDA, Color.rgb(45, 212, 191), AZUL};
        for (int i = 0; i < 3; i++) {
            View barra = new View(this);
            barra.setBackground(arredondado(coresLogo[i], dp(4)));
            LinearLayout.LayoutParams bp =
                    new LinearLayout.LayoutParams(dp(8), alturas[i]);
            bp.leftMargin = dp(3);
            bp.rightMargin = dp(3);
            bp.gravity = Gravity.CENTER_VERTICAL;
            barra.setLayoutParams(bp);
            logo.addView(barra);
        }
        tela.addView(logo);

        TextView titulo = new TextView(this);
        titulo.setText("Audio Eco");
        titulo.setTextSize(34);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(TEXTO);
        titulo.setGravity(Gravity.CENTER);
        tela.addView(titulo);

        TextView subtitulo = new TextView(this);
        subtitulo.setText("o som do PC no seu celular");
        subtitulo.setTextSize(15);
        subtitulo.setTextColor(TEXTO_FRACO);
        subtitulo.setGravity(Gravity.CENTER);
        subtitulo.setPadding(0, dp(4), 0, dp(28));
        tela.addView(subtitulo);

        estado = new TextView(this);
        estado.setText("Procurando o PC na Wi-Fi...");
        estado.setTextSize(18);
        estado.setTextColor(TEXTO);
        estado.setGravity(Gravity.CENTER);
        estado.setBackground(arredondado(CARTAO, dp(24)));
        estado.setPadding(dp(18), dp(10), dp(18), dp(10));
        tela.addView(estado);

        // Barrinha verde que mexe com o som.
        FrameLayout caixaBarra = new FrameLayout(this);
        LinearLayout.LayoutParams caixaParams =
                new LinearLayout.LayoutParams(dp(260), dp(10));
        caixaParams.topMargin = dp(16);
        caixaParams.bottomMargin = dp(28);
        caixaBarra.setLayoutParams(caixaParams);
        View trilho = new View(this);
        trilho.setBackground(arredondado(CARTAO, dp(6)));
        trilho.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(10)));
        caixaBarra.addView(trilho);
        barraSom = new View(this);
        GradientDrawable degradeBarra = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {ESMERALDA, Color.rgb(45, 212, 191), AZUL});
        degradeBarra.setCornerRadius(dp(6));
        barraSom.setBackground(degradeBarra);
        FrameLayout.LayoutParams barraParams =
                new FrameLayout.LayoutParams(0, dp(10));
        barraParams.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        barraSom.setLayoutParams(barraParams);
        caixaBarra.addView(barraSom);
        tela.addView(caixaBarra);

        FrameLayout anel = new FrameLayout(this);
        LinearLayout.LayoutParams anelParams =
                new LinearLayout.LayoutParams(dp(152), dp(152));
        anelParams.bottomMargin = dp(10);
        anel.setLayoutParams(anelParams);
        GradientDrawable desenhoAnel = new GradientDrawable();
        desenhoAnel.setShape(GradientDrawable.OVAL);
        desenhoAnel.setColor(Color.TRANSPARENT);
        desenhoAnel.setStroke(dp(2), Color.rgb(51, 65, 85));
        anel.setBackground(desenhoAnel);

        botaoPrincipal = new Button(this);
        botaoPrincipal.setTextSize(44);
        botaoPrincipal.setTextColor(Color.WHITE);
        FrameLayout.LayoutParams botaoParams =
                new FrameLayout.LayoutParams(dp(132), dp(132));
        botaoParams.gravity = Gravity.CENTER;
        botaoPrincipal.setLayoutParams(botaoParams);
        botaoPrincipal.setOnClickListener(
                v -> alternar(AudioService.ACAO_OUVIR, !AudioService.ouvindo));
        anel.addView(botaoPrincipal);
        tela.addView(anel);

        detalhe = new TextView(this);
        detalhe.setTextSize(14);
        detalhe.setTextColor(TEXTO_FRACO);
        detalhe.setGravity(Gravity.CENTER);
        detalhe.setPadding(0, dp(6), 0, dp(24));
        tela.addView(detalhe);


        LinearLayout linhaAcoes = new LinearLayout(this);
        linhaAcoes.setOrientation(LinearLayout.HORIZONTAL);
        linhaAcoes.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams acoesParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        acoesParams.bottomMargin = dp(20);
        linhaAcoes.setLayoutParams(acoesParams);

        botaoPausar = new Button(this);
        botaoPausar.setText("Pausar");
        botaoPausar.setTextSize(16);
        botaoPausar.setAllCaps(false);
        botaoPausar.setTextColor(TEXTO);
        botaoPausar.setBackground(arredondado(CARTAO, dp(24)));
        LinearLayout.LayoutParams pausarParams =
                new LinearLayout.LayoutParams(0, dp(52), 1f);
        pausarParams.rightMargin = dp(6);
        botaoPausar.setLayoutParams(pausarParams);
        botaoPausar.setOnClickListener(
                v -> alternar(AudioService.ACAO_OUVIR, !AudioService.ouvindo));
        linhaAcoes.addView(botaoPausar);

        Button botaoDesconectar = new Button(this);
        botaoDesconectar.setText("Desconectar");
        botaoDesconectar.setTextSize(16);
        botaoDesconectar.setAllCaps(false);
        botaoDesconectar.setTextColor(Color.rgb(248, 113, 113));
        GradientDrawable contorno = new GradientDrawable();
        contorno.setColor(Color.TRANSPARENT);
        contorno.setCornerRadius(dp(24));
        contorno.setStroke(dp(1), Color.rgb(248, 113, 113));
        botaoDesconectar.setBackground(contorno);
        LinearLayout.LayoutParams desconectarParams =
                new LinearLayout.LayoutParams(0, dp(52), 1f);
        desconectarParams.leftMargin = dp(6);
        botaoDesconectar.setLayoutParams(desconectarParams);
        botaoDesconectar.setOnClickListener(v -> {
            Intent parar = new Intent(this, AudioService.class)
                    .setAction(AudioService.ACAO_PARAR);
            startService(parar);
            relogio.postDelayed(this::atualizarTela, 300);
        });
        linhaAcoes.addView(botaoDesconectar);
        tela.addView(linhaAcoes);


        LinearLayout cartaoQualidade = new LinearLayout(this);
        cartaoQualidade.setOrientation(LinearLayout.VERTICAL);
        cartaoQualidade.setGravity(Gravity.CENTER_HORIZONTAL);
        cartaoQualidade.setBackground(arredondado(CARTAO, dp(20)));
        cartaoQualidade.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams cartaoParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        cartaoQualidade.setLayoutParams(cartaoParams);

        TextView rotuloQualidade = new TextView(this);
        rotuloQualidade.setText("Qualidade (se falhar, diminui)");
        rotuloQualidade.setTextColor(TEXTO_FRACO);
        rotuloQualidade.setGravity(Gravity.CENTER);
        rotuloQualidade.setPadding(0, 0, 0, dp(10));
        cartaoQualidade.addView(rotuloQualidade);

        LinearLayout linhaQualidade = new LinearLayout(this);
        linhaQualidade.setOrientation(LinearLayout.HORIZONTAL);
        linhaQualidade.setGravity(Gravity.CENTER);
        linhaQualidade.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        AudioService.qualidade = getSharedPreferences("audioeco", MODE_PRIVATE)
                .getString("qualidade", "auto");
        for (int i = 0; i < QUALIDADES.length; i++) {
            final String q = QUALIDADES[i];
            botoesQualidade[i] = new Button(this);
            botoesQualidade[i].setText(ROTULOS[i]);
            botoesQualidade[i].setTextSize(15);
            botoesQualidade[i].setAllCaps(false);
            botoesQualidade[i].setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams p =
                    new LinearLayout.LayoutParams(0, dp(48), 1f);
            p.leftMargin = dp(5);
            p.rightMargin = dp(5);
            botoesQualidade[i].setLayoutParams(p);
            botoesQualidade[i].setOnClickListener(v -> {
                AudioService.qualidade = q;
                getSharedPreferences("audioeco", MODE_PRIVATE)
                        .edit().putString("qualidade", q).apply();
                atualizarTela();
            });
            linhaQualidade.addView(botoesQualidade[i]);
        }
        cartaoQualidade.addView(linhaQualidade);
        tela.addView(cartaoQualidade);


        botaoBluetooth = new Button(this);
        botaoBluetooth.setText("🎧 Permitir Bluetooth (bateria do fone)");
        botaoBluetooth.setTextColor(TEXTO);
        botaoBluetooth.setBackground(arredondado(CARTAO, dp(14)));
        LinearLayout.LayoutParams bluetoothParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp(48));
        bluetoothParams.topMargin = dp(18);
        botaoBluetooth.setLayoutParams(bluetoothParams);
        botaoBluetooth.setOnClickListener(v -> pedirBluetooth());
        tela.addView(botaoBluetooth);

        LinearLayout pilula = new LinearLayout(this);
        pilula.setOrientation(LinearLayout.HORIZONTAL);
        pilula.setBackground(arredondado(CARTAO, 0));
        pilula.setPadding(dp(6), dp(6), dp(6), dp(6));
        android.widget.FrameLayout.LayoutParams pilulaParams =
                new android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, dp(56));
        pilulaParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        pilulaParams.bottomMargin = 0;
        pilula.setLayoutParams(pilulaParams);

        Button pilulaAudio = new Button(this);
        pilulaAudio.setText("Áudio");
        pilulaAudio.setTextSize(16);
        pilulaAudio.setAllCaps(false);
        pilulaAudio.setTextColor(Color.WHITE);
        GradientDrawable degradePilula = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {ESMERALDA, AZUL});
        degradePilula.setCornerRadius(dp(22));
        pilulaAudio.setBackground(degradePilula);
        pilulaAudio.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        pilula.addView(pilulaAudio);

        Button pilulaRemoto = new Button(this);
        pilulaRemoto.setText("Remoto");
        pilulaRemoto.setTextSize(16);
        pilulaRemoto.setAllCaps(false);
        pilulaRemoto.setTextColor(TEXTO_FRACO);
        pilulaRemoto.setBackground(arredondado(Color.TRANSPARENT, dp(22)));
        pilulaRemoto.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        pilulaRemoto.setOnClickListener(v -> startActivity(
                new Intent(this, ControleActivity.class)));
        pilula.addView(pilulaRemoto);

        tela.setPadding(margem, margem, margem, dp(110));
        android.widget.ScrollView rolagem =
                new android.widget.ScrollView(this);
        rolagem.addView(tela);
        android.widget.FrameLayout raiz =
                new android.widget.FrameLayout(this);
        GradientDrawable fundoRaiz = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] {Color.rgb(15, 23, 42), Color.rgb(2, 6, 23)});
        raiz.setBackground(fundoRaiz);
        raiz.addView(rolagem);
        raiz.addView(pilula);
        setContentView(raiz);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
        // Abriu o app: ja procura o PC.
        alternar(AudioService.ACAO_OUVIR, AudioService.ouvindo);
        atualizarTela();
    }

    private int dp(int valor) {
        return (int) (valor * densidade);
    }

    private GradientDrawable arredondado(int cor, int raio) {
        GradientDrawable desenho = new GradientDrawable();
        desenho.setColor(cor);
        desenho.setCornerRadius(raio);
        return desenho;
    }

    private GradientDrawable circulo(int cor) {
        GradientDrawable desenho = new GradientDrawable();
        desenho.setShape(GradientDrawable.OVAL);
        desenho.setColor(cor);
        return desenho;
    }

    private void alternar(String acao, boolean ligar) {
        Intent intent = new Intent(this, AudioService.class)
                .setAction(acao)
                .putExtra(AudioService.EXTRA_LIGAR, ligar);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        relogio.postDelayed(this::atualizarTela, 300);
    }

    private final Runnable atualizar = new Runnable() {
        @Override
        public void run() {
            atualizarTela();
            relogio.postDelayed(this, 100);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        AudioWidget.atualizar(this);
        relogio.post(atualizar);
    }

    @Override
    protected void onPause() {
        relogio.removeCallbacks(atualizar);
        super.onPause();
    }

    private boolean bluetoothPermitido() {
        return android.os.Build.VERSION.SDK_INT < 31
                || checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                        == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void pedirBluetooth() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("audioeco", MODE_PRIVATE);
        if (prefs.getBoolean("pediuBluetooth", false)
                && !shouldShowRequestPermissionRationale(
                        "android.permission.BLUETOOTH_CONNECT")) {
            // Sistema nao mostra mais o pedido: abre as configuracoes do app.
            Intent ajustes = new Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()));
            startActivity(ajustes);
            return;
        }
        prefs.edit().putBoolean("pediuBluetooth", true).apply();
        requestPermissions(
                new String[] {"android.permission.BLUETOOTH_CONNECT"}, 8);
    }

    /** Volume do celular de verdade (acima de 100% mostra o ganho do PC). */
    private int volumeMostrado() {
        if (AudioService.volumePct > 100) return AudioService.volumePct;
        try {
            android.media.AudioManager am = (android.media.AudioManager)
                    getSystemService(AUDIO_SERVICE);
            int maximo = am.getStreamMaxVolume(
                    android.media.AudioManager.STREAM_MUSIC);
            int atual = am.getStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC);
            if (maximo > 0) return atual * 100 / maximo;
        } catch (Exception ignored) {
        }
        return AudioService.volumePct;
    }

    private void atualizarTela() {
        if (botaoBluetooth != null) {
            botaoBluetooth.setVisibility(
                    bluetoothPermitido() ? View.GONE : View.VISIBLE);
        }
        boolean conectado = !AudioService.nomePc.isEmpty();
        estado.setText(conectado
                ? "Conectado: " + AudioService.nomePc
                : "Procurando o PC na Wi-Fi...");
        botaoPrincipal.setText(AudioService.ouvindo ? "❚❚" : "▶");
        if (botaoPausar != null) {
            botaoPausar.setText(AudioService.ouvindo ? "Pausar" : "Continuar");
        }
        GradientDrawable degradeBotao = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                AudioService.ouvindo
                        ? new int[] {Color.rgb(52, 211, 153), ESMERALDA}
                        : new int[] {Color.rgb(96, 165, 250), AZUL});
        degradeBotao.setShape(GradientDrawable.OVAL);
        botaoPrincipal.setBackground(degradeBotao);
        detalhe.setText(AudioService.ouvindo
                ? "Tocando em " + AudioService.qualidadeEfetiva
                        + "  •  perdidos: " + AudioService.pacotesPerdidos
                        + "  •  reserva: " + AudioService.bufferMs + " ms"
                        + "  •  volume: " + volumeMostrado() + "%"
                : "Toque para ouvir o PC");
        int largura = (int) (dp(260) * Math.min(1f, AudioService.nivel));
        FrameLayout.LayoutParams p =
                (FrameLayout.LayoutParams) barraSom.getLayoutParams();
        if (p.width != largura) {
            p.width = largura;
            barraSom.setLayoutParams(p);
        }
        for (int i = 0; i < QUALIDADES.length; i++) {
            boolean escolhida = QUALIDADES[i].equals(AudioService.qualidade);
            botoesQualidade[i].setBackground(arredondado(
                    escolhida ? AMBAR : Color.rgb(30, 41, 59), dp(24)));
            botoesQualidade[i].setTextColor(escolhida ? FUNDO : TEXTO);
        }
    }

}
