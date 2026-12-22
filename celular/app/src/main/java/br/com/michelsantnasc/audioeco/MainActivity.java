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
import android.widget.SeekBar;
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
    private final Button[] botoesQualidade = new Button[4];
    private static final String[] QUALIDADES = {"auto", "alta", "media", "baixa"};
    private static final String[] ROTULOS = {"Auto", "Alta", "Media", "Baixa"};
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
        tela.setBackgroundColor(FUNDO);
        tela.setPadding(margem, margem, margem, margem);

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
        barraSom.setBackground(arredondado(ESMERALDA, dp(6)));
        FrameLayout.LayoutParams barraParams =
                new FrameLayout.LayoutParams(0, dp(10));
        barraParams.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        barraSom.setLayoutParams(barraParams);
        caixaBarra.addView(barraSom);
        tela.addView(caixaBarra);

        botaoPrincipal = new Button(this);
        botaoPrincipal.setTextSize(44);
        botaoPrincipal.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams botaoParams =
                new LinearLayout.LayoutParams(dp(132), dp(132));
        botaoParams.bottomMargin = dp(10);
        botaoPrincipal.setLayoutParams(botaoParams);
        botaoPrincipal.setOnClickListener(
                v -> alternar(AudioService.ACAO_OUVIR, !AudioService.ouvindo));
        tela.addView(botaoPrincipal);

        detalhe = new TextView(this);
        detalhe.setTextSize(14);
        detalhe.setTextColor(TEXTO_FRACO);
        detalhe.setGravity(Gravity.CENTER);
        detalhe.setPadding(0, dp(6), 0, dp(24));
        tela.addView(detalhe);

        TextView rotuloVolume = new TextView(this);
        rotuloVolume.setText("Volume");
        rotuloVolume.setTextColor(TEXTO_FRACO);
        rotuloVolume.setGravity(Gravity.CENTER);
        tela.addView(rotuloVolume);

        SeekBar volume = new SeekBar(this);
        volume.setMax(100);
        int volumeSalvo = getSharedPreferences("audioeco", MODE_PRIVATE)
                .getInt("volume", 100);
        volume.setProgress(volumeSalvo);
        AudioService.volume = volumeSalvo / 100f;
        LinearLayout.LayoutParams volumeParams =
                new LinearLayout.LayoutParams(dp(260), LinearLayout.LayoutParams.WRAP_CONTENT);
        volumeParams.bottomMargin = dp(20);
        volume.setLayoutParams(volumeParams);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar barra, int progresso, boolean doUsuario) {
                AudioService.volume = progresso / 100f;
                if (doUsuario) {
                    getSharedPreferences("audioeco", MODE_PRIVATE)
                            .edit().putInt("volume", progresso).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar barra) { }

            @Override
            public void onStopTrackingTouch(SeekBar barra) { }
        });
        tela.addView(volume);

        TextView rotuloQualidade = new TextView(this);
        rotuloQualidade.setText("Qualidade (se falhar, diminui)");
        rotuloQualidade.setTextColor(TEXTO_FRACO);
        rotuloQualidade.setGravity(Gravity.CENTER);
        rotuloQualidade.setPadding(0, 0, 0, dp(10));
        tela.addView(rotuloQualidade);

        LinearLayout linhaQualidade = new LinearLayout(this);
        linhaQualidade.setOrientation(LinearLayout.HORIZONTAL);
        linhaQualidade.setGravity(Gravity.CENTER);
        AudioService.qualidade = getSharedPreferences("audioeco", MODE_PRIVATE)
                .getString("qualidade", "auto");
        for (int i = 0; i < QUALIDADES.length; i++) {
            final String q = QUALIDADES[i];
            botoesQualidade[i] = new Button(this);
            botoesQualidade[i].setText(ROTULOS[i]);
            botoesQualidade[i].setTextSize(16);
            LinearLayout.LayoutParams p =
                    new LinearLayout.LayoutParams(dp(76), dp(48));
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
        tela.addView(linhaQualidade);

        TextView dica = new TextView(this);
        dica.setText("Use fone para nao dar eco.\nO programinha do PC precisa estar aberto.");
        dica.setTextColor(TEXTO_FRACO);
        dica.setGravity(Gravity.CENTER);
        dica.setPadding(0, dp(26), 0, 0);
        tela.addView(dica);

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

        setContentView(tela);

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
        botaoPrincipal.setBackground(circulo(AudioService.ouvindo ? ESMERALDA : AZUL));
        detalhe.setText(AudioService.ouvindo
                ? "Tocando em " + AudioService.qualidadeEfetiva
                        + "  •  perdidos: " + AudioService.pacotesPerdidos
                        + "  •  reserva: " + AudioService.bufferMs + " ms"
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
                    escolhida ? AMBAR : CARTAO, dp(24)));
            botoesQualidade[i].setTextColor(escolhida ? FUNDO : TEXTO);
        }
    }

}
