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
import java.util.Arrays;
import java.util.TreeMap;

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
    public static volatile long pacotesPerdidos = 0;
    public static volatile int bufferMs = 0;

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

    // Buffer de jitter: guarda alguns pacotes para absorver a variacao da
    // Wi-Fi, toca na ordem do numero de sequencia, disfarca pacote perdido
    // repetindo o anterior mais baixo, limita o atraso pulando pacotes se
    // acumular demais e corrige a deriva de relogio PC x celular tirando ou
    // repetindo 1 frame de vez em quando (inaudivel).
    private static final int ALVO_PACOTES = 6;   // ~60 ms de reserva
    private static final int MAX_PACOTES = 14;   // acima disso pula p/ nao atrasar

    private void iniciarOuvir() {
        ouvindo = true;
        final TreeMap<Long, byte[]> fila = new TreeMap<>();
        final Object trava = new Object();

        // Recebe e enfileira por numero de sequencia.
        threadOuvir = new Thread(() -> {
            try {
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
                    int tam = pacote.getLength();
                    if (tam <= CABECALHO) continue;
                    if (buffer[0] != 'A' || buffer[1] != 'U' || buffer[2] != 'P' || buffer[3] != 'C') {
                        continue;
                    }
                    long seq = ((buffer[4] & 0xFFL) << 24) | ((buffer[5] & 0xFFL) << 16)
                            | ((buffer[6] & 0xFFL) << 8) | (buffer[7] & 0xFFL);
                    byte[] pcm = Arrays.copyOfRange(buffer, CABECALHO, tam);
                    pacotesRecebidos++;
                    synchronized (trava) {
                        fila.put(seq, pcm);
                        trava.notifyAll();
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (socketOuvir != null) socketOuvir.close();
                synchronized (trava) { trava.notifyAll(); }
            }
        }, "ouvir-recebe");
        threadOuvir.start();

        // Toca na ordem, com reserva, disfarce de perda e correcao de deriva.
        new Thread(() -> {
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
                        .setBufferSizeInBytes(Math.max(minimo, FRAMES * 2 * 2 * 4))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                tocador.play();

                long esperado = -1;
                byte[] ultimo = null;
                while (ativo && ouvindo) {
                    byte[] pcm = null;
                    synchronized (trava) {
                        // Espera encher a reserva antes de comecar (e ao reconectar).
                        while (ativo && ouvindo && fila.size() < ALVO_PACOTES) {
                            trava.wait(200);
                        }
                        if (!ativo || !ouvindo) break;
                        if (esperado < 0 || !fila.containsKey(esperado)) {
                            long primeiro = fila.firstKey();
                            // Salto grande = PC reiniciou ou atraso demais: ressincroniza.
                            if (esperado < 0 || Math.abs(primeiro - esperado) > MAX_PACOTES) {
                                esperado = primeiro;
                            }
                        }
                        if (fila.size() > MAX_PACOTES) {
                            // Acumulou: pula os mais antigos p/ o atraso nao crescer.
                            while (fila.size() > ALVO_PACOTES + 2) fila.pollFirstEntry();
                            esperado = fila.firstKey();
                        }
                        pcm = fila.remove(esperado);
                        if (pcm == null) {
                            // Pacote perdido: espera um tiquinho, depois disfarca.
                            trava.wait(15);
                            pcm = fila.remove(esperado);
                        }
                        bufferMs = fila.size() * 10;
                    }
                    if (pcm == null) {
                        pacotesPerdidos++;
                        pcm = ultimo != null ? atenuar(ultimo) : new byte[FRAMES * 4];
                    } else {
                        ultimo = pcm;
                    }
                    esperado++;
                    // Deriva: reserva cheia demais tira 1 frame; vazia repete 1.
                    int naFila;
                    synchronized (trava) { naFila = fila.size(); }
                    if (naFila > ALVO_PACOTES + 3 && pcm.length > 8) {
                        tocador.write(pcm, 4, pcm.length - 4);
                    } else if (naFila < ALVO_PACOTES - 2 && pcm.length >= 4) {
                        tocador.write(pcm, 0, 4);
                        tocador.write(pcm, 0, pcm.length);
                    } else {
                        tocador.write(pcm, 0, pcm.length);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                ouvindo = false;
                bufferMs = 0;
                if (tocador != null) {
                    try { tocador.stop(); } catch (Exception ignored) { }
                    tocador.release();
                }
            }
        }, "ouvir-toca").start();
    }

    private static byte[] atenuar(byte[] pcm) {
        byte[] copia = pcm.clone();
        for (int i = 0; i + 1 < copia.length; i += 2) {
            int amostra = (short) ((copia[i] & 0xFF) | (copia[i + 1] << 8));
            amostra = amostra * 6 / 10;
            copia[i] = (byte) (amostra & 0xFF);
            copia[i + 1] = (byte) ((amostra >> 8) & 0xFF);
        }
        return copia;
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
