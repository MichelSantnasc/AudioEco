package br.com.michelsantnasc.audioeco;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Uma tela so, sem enfeite: estado + dois botoes. */
public class MainActivity extends Activity {

    private TextView estado;
    private Button botaoOuvir;
    private Button botaoMic;
    private final Handler relogio = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setGravity(Gravity.CENTER);
        int margem = (int) (24 * getResources().getDisplayMetrics().density);
        tela.setPadding(margem, margem, margem, margem);

        TextView titulo = new TextView(this);
        titulo.setText("Audio Eco");
        titulo.setTextSize(32);
        titulo.setGravity(Gravity.CENTER);
        tela.addView(titulo);

        estado = new TextView(this);
        estado.setText("Procurando o PC na Wi-Fi...");
        estado.setTextSize(16);
        estado.setGravity(Gravity.CENTER);
        estado.setPadding(0, margem, 0, margem);
        tela.addView(estado);

        botaoOuvir = new Button(this);
        botaoOuvir.setTextSize(20);
        botaoOuvir.setOnClickListener(v -> alternar(AudioService.ACAO_OUVIR, !AudioService.ouvindo));
        tela.addView(botaoOuvir);

        botaoMic = new Button(this);
        botaoMic.setTextSize(20);
        botaoMic.setOnClickListener(v -> {
            if (!AudioService.micLigado
                    && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
                return;
            }
            alternar(AudioService.ACAO_MIC, !AudioService.micLigado);
        });
        tela.addView(botaoMic);

        TextView dica = new TextView(this);
        dica.setText("Use fone para nao dar eco.\nO programinha do PC precisa estar aberto.");
        dica.setGravity(Gravity.CENTER);
        dica.setPadding(0, margem, 0, 0);
        tela.addView(dica);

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
            relogio.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        relogio.post(atualizar);
    }

    @Override
    protected void onPause() {
        relogio.removeCallbacks(atualizar);
        super.onPause();
    }

    private void atualizarTela() {
        if (AudioService.nomePc.isEmpty()) {
            estado.setText("Procurando o PC na Wi-Fi...");
        } else {
            estado.setText("Conectado: " + AudioService.nomePc
                    + "\nRecebidos: " + AudioService.pacotesRecebidos
                    + "  |  Mic enviados: " + AudioService.pacotesEnviados);
        }
        botaoOuvir.setText(AudioService.ouvindo ? "Ouvir o PC: LIGADO" : "Ouvir o PC");
        botaoOuvir.setBackgroundColor(AudioService.ouvindo ? Color.rgb(16, 185, 129) : Color.LTGRAY);
        botaoMic.setText(AudioService.micLigado ? "Microfone: LIGADO" : "Microfone");
        botaoMic.setBackgroundColor(AudioService.micLigado ? Color.rgb(37, 99, 235) : Color.LTGRAY);
    }
}
