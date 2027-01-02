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
    private AnelView botaoPrincipal;
    private View barraSom;
    private Button botaoBluetooth;
    private Button botaoPausar;
    private Button botaoDesconectar;
    private Button botaoRemoto;
    private TextView estadoCabecalho;
    private final Button[] botoesQualidade = new Button[4];
    private static final String[] QUALIDADES = {"auto", "alta", "media", "baixa"};
    private static final String[] ROTULOS = {"Auto", "Alta", "Média", "Baixa"};
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private float densidade;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pedirPermissoes();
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
        LinearLayout cabecalho = new LinearLayout(this);
        cabecalho.setOrientation(LinearLayout.HORIZONTAL);
        cabecalho.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams cabParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cabParams.bottomMargin = dp(18);
        cabecalho.setLayoutParams(cabParams);
        logoParams.bottomMargin = 0;
        cabecalho.addView(logo);
        LinearLayout colunaTitulo = new LinearLayout(this);
        colunaTitulo.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colunaParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        colunaParams.leftMargin = dp(14);
        colunaTitulo.setLayoutParams(colunaParams);
        TextView titulo = new TextView(this);
        titulo.setText("Audio Eco");
        titulo.setTextSize(28);
        titulo.setTypeface(Typeface.DEFAULT_BOLD);
        titulo.setTextColor(TEXTO);
        colunaTitulo.addView(titulo);
        estadoCabecalho = new TextView(this);
        estadoCabecalho.setText("Offline");
        estadoCabecalho.setTextSize(15);
        estadoCabecalho.setTextColor(TEXTO_FRACO);
        colunaTitulo.addView(estadoCabecalho);
        cabecalho.addView(colunaTitulo);
        Button botaoConfig = new Button(this);
        botaoConfig.setText("⚙️");
        botaoConfig.setTextSize(20);
        botaoConfig.setTextColor(TEXTO);
        botaoConfig.setBackground(arredondado(CARTAO, dp(24)));
        botaoConfig.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        botaoConfig.setOnClickListener(v -> abrirConfiguracoes());
        cabecalho.addView(botaoConfig);
        tela.addView(cabecalho);

        estado = new TextView(this);
        estado.setText("Procurando o PC na Wi-Fi...");
        estado.setTextSize(18);
        estado.setTextColor(TEXTO);
        estado.setGravity(Gravity.CENTER);
        estado.setBackground(arredondado(CARTAO, dp(24)));
        estado.setPadding(dp(18), dp(10), dp(18), dp(10));
        estado.setVisibility(View.GONE);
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

        botaoPrincipal = new AnelView(this);
        FrameLayout.LayoutParams botaoParams =
                new FrameLayout.LayoutParams(dp(132), dp(132));
        botaoParams.gravity = Gravity.CENTER;
        botaoPrincipal.setLayoutParams(botaoParams);
        botaoPrincipal.setOuvinte(new AnelView.AoTocar() {
            @Override public void tocar() {
                if (AudioService.ouvindo) {
                    Intent parar = new Intent(MainActivity.this,
                            AudioService.class)
                            .setAction(AudioService.ACAO_PARAR);
                    startService(parar);
                } else {
                    alternar(AudioService.ACAO_OUVIR, true);
                }
                relogio.postDelayed(MainActivity.this::atualizarTela, 300);
            }
            @Override public void segurarCompleto() {
                Intent parar = new Intent(MainActivity.this, AudioService.class)
                        .setAction(AudioService.ACAO_PARAR);
                startService(parar);
                relogio.postDelayed(MainActivity.this::atualizarTela, 300);
            }
        });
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
        botaoPausar.setText("🔇 Mudo");
        botaoPausar.setTextSize(16);
        botaoPausar.setAllCaps(false);
        botaoPausar.setTextColor(TEXTO);
        botaoPausar.setBackground(arredondado(CARTAO, dp(24)));
        LinearLayout.LayoutParams pausarParams =
                new LinearLayout.LayoutParams(0, dp(52), 1f);

        botaoPausar.setLayoutParams(pausarParams);
        botaoPausar.setOnClickListener(v -> {
            alternar(AudioService.ACAO_MUDO, !AudioService.mudo);
            relogio.postDelayed(this::atualizarTela, 200);
        });
        linhaAcoes.addView(botaoPausar);

        tela.addView(linhaAcoes);


        botaoRemoto = new Button(this);
        botaoRemoto.setText("🖱 Remoto");
        botaoRemoto.setTextSize(17);
        botaoRemoto.setAllCaps(false);
        botaoRemoto.setTextColor(Color.WHITE);
        GradientDrawable degradeRemoto = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {ESMERALDA, AZUL});
        degradeRemoto.setCornerRadius(dp(24));
        botaoRemoto.setBackground(degradeRemoto);
        LinearLayout.LayoutParams remotoParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        remotoParams.bottomMargin = dp(20);
        botaoRemoto.setLayoutParams(remotoParams);
        botaoRemoto.setOnClickListener(v -> startActivity(
                new Intent(this, ControleActivity.class)));
        tela.addView(botaoRemoto);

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
        Button botaoBateria = new Button(this);
        botaoBateria.setText("🔋 Liberar bateria (pra não fechar sozinho)");
        botaoBateria.setTextSize(15);
        botaoBateria.setAllCaps(false);
        botaoBateria.setTextColor(TEXTO);
        botaoBateria.setBackground(arredondado(CARTAO, dp(24)));
        LinearLayout.LayoutParams bateriaParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        bateriaParams.bottomMargin = dp(20);
        botaoBateria.setLayoutParams(bateriaParams);
        botaoBateria.setVisibility(bateriaLiberada()
                ? View.GONE : View.VISIBLE);
        botaoBateria.setOnClickListener(v -> {
            Intent liberar = new Intent(
                    android.provider.Settings
                            .ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + getPackageName()));
            startActivity(liberar);
        });
        tela.addView(botaoBateria);

        tela.setPadding(margem, margem, margem, margem);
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
        setContentView(raiz);

        // Abriu o app: ja procura o PC.
        alternar(AudioService.ACAO_OUVIR, AudioService.ouvindo);
        atualizarTela();
    }

    /** Pede de uma vez o que falta: notificacao e Bluetooth. */
    private void pedirPermissoes() {
        java.util.List<String> faltam = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            faltam.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                        != PackageManager.PERMISSION_GRANTED) {
            faltam.add("android.permission.BLUETOOTH_CONNECT");
        }
        if (!faltam.isEmpty()) {
            requestPermissions(faltam.toArray(new String[0]), 2);
        }
    }

    private boolean bateriaLiberada() {
        android.os.PowerManager energia = (android.os.PowerManager)
                getSystemService(POWER_SERVICE);
        return energia.isIgnoringBatteryOptimizations(getPackageName());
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

    private void abrirConfiguracoes() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("audioeco", MODE_PRIVATE);
        LinearLayout caixa = new LinearLayout(this);
        caixa.setOrientation(LinearLayout.VERTICAL);
        caixa.setPadding(dp(20), dp(8), dp(20), dp(8));
        android.widget.Switch chaveProcurar = new android.widget.Switch(this);
        chaveProcurar.setText("Procurar o PC por 10 minutos ao desconectar");
        chaveProcurar.setTextSize(15);
        chaveProcurar.setChecked(prefs.getBoolean("procurarPc", true));
        chaveProcurar.setOnCheckedChangeListener((v, ligado) ->
                prefs.edit().putBoolean("procurarPc", ligado).apply());
        caixa.addView(chaveProcurar);
        TextView ajuda = new TextView(this);
        ajuda.setText("Desligado: desconectou do PC, fica offline "
                + "e não procura mais.");
        ajuda.setTextSize(13);
        ajuda.setPadding(0, dp(2), 0, dp(14));
        caixa.addView(ajuda);
        android.widget.Switch chaveRemoto = new android.widget.Switch(this);
        chaveRemoto.setText("Ocultar o botão Remoto");
        chaveRemoto.setTextSize(15);
        chaveRemoto.setChecked(prefs.getBoolean("ocultarRemoto", false));
        chaveRemoto.setOnCheckedChangeListener((v, ligado) -> {
            prefs.edit().putBoolean("ocultarRemoto", ligado).apply();
            atualizarTela();
        });
        caixa.addView(chaveRemoto);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Configurações")
                .setView(caixa)
                .setPositiveButton("Fechar", null)
                .show();
    }

    private void atualizarTela() {
        if (botaoBluetooth != null) {
            botaoBluetooth.setVisibility(
                    bluetoothPermitido() ? View.GONE : View.VISIBLE);
        }
        boolean conectado = !AudioService.nomePc.isEmpty();
        estado.setText(conectado
                ? "Conectado: " + AudioService.nomePc
                : AudioService.ouvindo
                        ? "Procurando o PC na Wi-Fi..." : "Offline");
        if (estadoCabecalho != null) {
            estadoCabecalho.setText(conectado
                    ? "Conectado: " + AudioService.nomePc
                    : AudioService.ouvindo
                            ? "Procurando o PC na Wi-Fi..." : "Offline");
            estadoCabecalho.setTextColor(conectado
                    ? Color.rgb(52, 211, 153) : TEXTO_FRACO);
        }
        if (botaoRemoto != null) {
            GradientDrawable degrade = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    conectado
                            ? new int[] {ESMERALDA, AZUL}
                            : new int[] {Color.rgb(220, 38, 38),
                                    Color.rgb(153, 27, 27)});
            degrade.setCornerRadius(dp(24));
            botaoRemoto.setBackground(degrade);
        }
        if (botaoDesconectar != null) {
            if (AudioService.ouvindo) {
                botaoDesconectar.setText("Desconectar");
                botaoDesconectar.setTextColor(Color.rgb(248, 113, 113));
                GradientDrawable contorno = new GradientDrawable();
                contorno.setColor(Color.TRANSPARENT);
                contorno.setCornerRadius(dp(24));
                contorno.setStroke(dp(1), Color.rgb(248, 113, 113));
                botaoDesconectar.setBackground(contorno);
            } else {
                botaoDesconectar.setText("Conectar");
                botaoDesconectar.setTextColor(Color.WHITE);
                botaoDesconectar.setBackground(
                        arredondado(ESMERALDA, dp(24)));
            }
        }
        if (botaoRemoto != null) {
            boolean ocultar = getSharedPreferences("audioeco", MODE_PRIVATE)
                    .getBoolean("ocultarRemoto", false);
            botaoRemoto.setVisibility(ocultar ? View.GONE : View.VISIBLE);
        }
        botaoPausar.setText(AudioService.mudo ? "🔊 Desmutar" : "🔇 Mudo");
        int estadoOrbe = AudioService.ouvindo
                ? (AudioService.nomePc.isEmpty()
                        ? AnelView.CONECTANDO : AnelView.TOCANDO)
                : (AudioService.nomePc.isEmpty()
                        ? AnelView.PROCURANDO : AnelView.PAUSADO);
        botaoPrincipal.atualizar(AudioService.nivel, estadoOrbe);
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
