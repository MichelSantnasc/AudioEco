package br.com.michelsantnasc.audioeco;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.os.Build;
import android.os.IBinder;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Audio Eco: os dois sentidos com o programinha do PC, so na Wi-Fi de casa.
 *  - Ouvir: recebe UDP 50005 (PCM 48 kHz estereo) e toca.
 *  - Microfone: grava mono 48 kHz e manda UDP 50006 para o PC.
 *  - Descoberta: manda AUDIO_PC_HELLO em broadcast na 50004 e aprende o IP
 *    do PC pela resposta AUDIO_PC_OK.
 * Protocolo igual ao do PC: cabecalho de 16 bytes (magic AUPC, seq, taxa,
 * canais, reservado, frames; big-endian) + PCM 16-bit little-endian.
 */
public class AudioService extends Service {

    public static final String ACAO_OUVIR = "ouvir";
    public static final String ACAO_MIC = "mic";
    public static final String ACAO_PARAR = "parar";
    public static final String EXTRA_LIGAR = "ligar";

    // Estado lido pela tela (simples de proposito, uso pessoal).
    public static volatile boolean rodando = false;
    public static volatile boolean ouvindo = false;
    public static volatile boolean micLigado = false;
    public static volatile String nomePc = "";
    public static volatile long pacotesRecebidos = 0;
    public static volatile long pacotesEnviados = 0;

    private static final int PORTA_DESCOBERTA = 50004;
    private static final int PORTA_SOM_PC = 50005;
    private static final int PORTA_MIC = 50006;
    private static final int TAXA = 48000;
    private static final int FRAMES = 480; // 10 ms
    private static final int CABECALHO = 16;

    private volatile boolean ativo = false;
    private volatile InetAddress ipPc = null;
    private volatile long ultimoContatoPc = 0;
    private Thread threadDescoberta;
    private Thread threadOuvir;
    private Thread threadMic;
    private DatagramSocket socketDescoberta;
    private DatagramSocket socketOuvir;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String acao = intent != null ? intent.getAction() : null;
        boolean ligar = intent != null && intent.getBooleanExtra(EXTRA_LIGAR, true);

        if (ACAO_PARAR.equals(acao)) {
            pararTudo();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!ativo) {
            ativo = true;
            rodando = true;
            iniciarDescoberta();
        }
        if (ACAO_OUVIR.equals(acao)) {
            if (ligar && !ouvindo) iniciarOuvir();
            if (!ligar) ouvindo = false;
        }
        if (ACAO_MIC.equals(acao)) {
            if (ligar && !micLigado) iniciarMic();
            if (!ligar) micLigado = false;
        }
        mostrarNotificacao();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        pararTudo();
        super.onDestroy();
    }

    private void pararTudo() {
        ativo = false;
        rodando = false;
        ouvindo = false;
        micLigado = false;
        if (socketDescoberta != null) socketDescoberta.close();
        if (socketOuvir != null) socketOuvir.close();
    }

    // ---------- descoberta do PC na rede ----------

    private void iniciarDescoberta() {
        threadDescoberta = new Thread(() -> {
            try {
                socketDescoberta = new DatagramSocket(PORTA_DESCOBERTA);
                socketDescoberta.setBroadcast(true);
                socketDescoberta.setSoTimeout(1000);
                byte[] hello = "AUDIO_PC_HELLO".getBytes("UTF-8");
                InetAddress broadcast = InetAddress.getByName("255.255.255.255");
                byte[] buffer = new byte[1024];
                long ultimoHello = 0;
                while (ativo) {
                    long agora = System.currentTimeMillis();
                    if (agora - ultimoHello > 2000) {
                        ultimoHello = agora;
                        try {
                            socketDescoberta.send(new DatagramPacket(
                                    hello, hello.length, broadcast, PORTA_DESCOBERTA));
                        } catch (Exception ignored) {
                        }
                    }
                    try {
                        DatagramPacket pacote = new DatagramPacket(buffer, buffer.length);
                        socketDescoberta.receive(pacote);
                        String texto = new String(pacote.getData(), 0, pacote.getLength(), "UTF-8");
                        if (texto.startsWith("AUDIO_PC_OK")) {
                            ipPc = pacote.getAddress();
                            ultimoContatoPc = System.currentTimeMillis();
                            String[] partes = texto.split(" ", 2);
                            nomePc = partes.length > 1 ? partes[1].trim() : ipPc.getHostAddress();
                        }
                    } catch (Exception ignored) {
                        // timeout de 1s: volta e manda HELLO de novo
                    }
                    if (ipPc != null && System.currentTimeMillis() - ultimoContatoPc > 8000) {
                        ipPc = null;
                        nomePc = "";
                    }
                }
            } catch (Exception ignored) {
            }
        }, "descoberta");
        threadDescoberta.start();
    }

    // ---------- PC -> celular (ouvir) ----------

    private void iniciarOuvir() {
        ouvindo = true;
        threadOuvir = new Thread(() -> {
            AudioTrack tocador = null;
            try {
                int minimo = AudioTrack.getMinBufferSize(TAXA,
                        AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                tocador = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(TAXA)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build())
                        .setBufferSizeInBytes(Math.max(minimo, FRAMES * 2 * 2 * 6))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                tocador.play();

                socketOuvir = new DatagramSocket(PORTA_SOM_PC);
                socketOuvir.setReceiveBufferSize(256 * 1024);
                socketOuvir.setSoTimeout(1000);
                byte[] buffer = new byte[65535];
                while (ativo && ouvindo) {
                    DatagramPacket pacote = new DatagramPacket(buffer, buffer.length);
                    try {
                        socketOuvir.receive(pacote);
                    } catch (Exception e) {
                        continue;
                    }
                    if (pacote.getLength() <= CABECALHO) continue;
                    if (buffer[0] != 'A' || buffer[1] != 'U' || buffer[2] != 'P' || buffer[3] != 'C') {
                        continue;
                    }
                    pacotesRecebidos++;
                    tocador.write(buffer, CABECALHO, pacote.getLength() - CABECALHO);
                }
            } catch (Exception ignored) {
            } finally {
                ouvindo = false;
                if (socketOuvir != null) socketOuvir.close();
                if (tocador != null) {
                    try { tocador.stop(); } catch (Exception ignored) { }
                    tocador.release();
                }
            }
        }, "ouvir-pc");
        threadOuvir.start();
    }

    // ---------- celular -> PC (microfone) ----------

    private void iniciarMic() {
        micLigado = true;
        threadMic = new Thread(() -> {
            AudioRecord gravador = null;
            DatagramSocket socket = null;
            try {
                int minimo = AudioRecord.getMinBufferSize(TAXA,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                gravador = new AudioRecord(
                        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                        TAXA, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(minimo, FRAMES * 2 * 4));
                if (AcousticEchoCanceler.isAvailable()) {
                    AcousticEchoCanceler cancelador =
                            AcousticEchoCanceler.create(gravador.getAudioSessionId());
                    if (cancelador != null) cancelador.setEnabled(true);
                }
                gravador.startRecording();
                socket = new DatagramSocket();

                byte[] pcm = new byte[FRAMES * 2];
                int seq = 0;
                while (ativo && micLigado) {
                    int lidos = gravador.read(pcm, 0, pcm.length);
                    if (lidos <= 0) continue;
                    InetAddress destino = ipPc;
                    if (destino == null) continue; // ainda procurando o PC
                    ByteBuffer pacote = ByteBuffer.allocate(CABECALHO + lidos);
                    pacote.order(ByteOrder.BIG_ENDIAN);
                    pacote.put(new byte[]{'A', 'U', 'P', 'C'});
                    pacote.putInt(seq++);
                    pacote.putInt(TAXA);
                    pacote.put((byte) 1); // canais
                    pacote.put((byte) 0); // reservado
                    pacote.putShort((short) (lidos / 2));
                    pacote.put(pcm, 0, lidos);
                    socket.send(new DatagramPacket(
                            pacote.array(), pacote.array().length, destino, PORTA_MIC));
                    pacotesEnviados++;
                }
            } catch (Exception ignored) {
            } finally {
                micLigado = false;
                if (socket != null) socket.close();
                if (gravador != null) {
                    try { gravador.stop(); } catch (Exception ignored) { }
                    gravador.release();
                }
            }
        }, "mic-celular");
        threadMic.start();
    }

    // ---------- notificacao (servico em primeiro plano) ----------

    private void mostrarNotificacao() {
        String canalId = "audio_eco";
        NotificationManager gerente = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            gerente.createNotificationChannel(new NotificationChannel(
                    canalId, "Audio Eco", NotificationManager.IMPORTANCE_LOW));
        }
        Intent abrir = new Intent(this, MainActivity.class);
        PendingIntent abrirPendente = PendingIntent.getActivity(
                this, 0, abrir, PendingIntent.FLAG_IMMUTABLE);
        Intent parar = new Intent(this, AudioService.class).setAction(ACAO_PARAR);
        PendingIntent pararPendente = PendingIntent.getService(
                this, 1, parar, PendingIntent.FLAG_IMMUTABLE);

        String texto = nomePc.isEmpty() ? "Procurando o PC na Wi-Fi..."
                : "Conectado: " + nomePc;
        Notification notificacao = new Notification.Builder(this, canalId)
                .setContentTitle("Audio Eco")
                .setContentText(texto)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(abrirPendente)
                .addAction(new Notification.Action.Builder(
                        null, "Parar", pararPendente).build())
                .setOngoing(true)
                .build();

        int tipo = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
        if (micLigado && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tipo |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notificacao, tipo);
        } else {
            startForeground(1, notificacao);
        }
    }
}
