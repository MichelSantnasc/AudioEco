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
import android.net.wifi.WifiManager;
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
    public static final String ACAO_ALTERNAR = "alternar"; // widget
    public static final String ACAO_MUDO = "mudo";
    public static final String EXTRA_LIGAR = "ligar";

    // Estado lido pela tela (simples de proposito, uso pessoal).
    public static volatile boolean rodando = false;
    public static volatile boolean ouvindo = false;
    public static volatile boolean mudo = false;
    public static volatile boolean micLigado = false;
    public static volatile String nomePc = "";
    private volatile long procurandoDesde = 0;
    private volatile boolean jaConectou = false;
    public static volatile long pacotesRecebidos = 0;
    public static volatile long pacotesEnviados = 0;
    public static volatile long pacotesPerdidos = 0;
    public static volatile int bufferMs = 0;
    // Escolha na tela: auto, alta, media ou baixa. No auto, quem decide e
    // a perda de pacotes medida aqui; nas outras, manda a pessoa.
    public static volatile String qualidade = "auto";
    // Qualidade valendo agora (no manual e igual a escolha).
    public static volatile String qualidadeEfetiva = "alta";
    public static volatile float nivel = 0f;   // forca do som agora (0 a 1)
    public static volatile float volume = 1f;  // ganho interno (>100% do PC)
    public static volatile int volumePct = 100;  // volume mostrado na tela
    private static volatile int taxaAtual = 48000;
    private static volatile int canaisAtual = 2;

    private static int alvoPacotes() {
        if ("baixa".equals(qualidadeEfetiva)) return 25;  // ~250 ms de reserva
        if ("media".equals(qualidadeEfetiva)) return 12;  // ~120 ms
        return 6;                                          // ~60 ms
    }

    private static int maxPacotes() {
        return alvoPacotes() + 15;
    }

    private static final int PORTA_DESCOBERTA = 50004;
    private static final int PORTA_SOM_PC = 50005;
    private static final int PORTA_MIC = 50006;
    private static final int TAXA = 48000;
    private static final int FRAMES = 480; // 10 ms
    private static final int CABECALHO = 16;

    private volatile boolean ativo = false;
    public static volatile InetAddress ipPc = null;
    private volatile long ultimoContatoPc = 0;
    private volatile long ultimoSom = 0; // ultimo pacote com som de verdade
    private volatile boolean pausadoPorSilencio = false;
    private Thread threadDescoberta;
    private Thread threadOuvir;
    private Thread threadMic;
    private DatagramSocket socketDescoberta;
    private WifiManager.WifiLock travaWifi;
    public static final float[] historicoNivel = new float[40]; // onda do widget
    private long maiorSequenciaRecebida = -1;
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
            iniciarMonitorQualidade();
            iniciarOndaNotificacao();
        }
        if (ACAO_OUVIR.equals(acao)) {
            if (ligar && !ouvindo) iniciarOuvir();
            if (!ligar) ouvindo = false;
        }
        if (ACAO_ALTERNAR.equals(acao)) {
            // Widget: conectado alterna o mudo; desconectado conecta.
            if (ouvindo) mudo = !mudo;
            else { mudo = false; iniciarOuvir(); }
        }
        if (ACAO_MUDO.equals(acao)) {
            if (!ouvindo) iniciarOuvir();
            // Widget nao manda o extra: alterna. App manda: obedece.
            mudo = intent.hasExtra(EXTRA_LIGAR) ? ligar : !mudo;
        }
        if (ACAO_MIC.equals(acao)) {
            if (ligar && !micLigado) iniciarMic();
            if (!ligar) micLigado = false;
        }
        mostrarNotificacao();
        AudioWidget.atualizar(this);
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
        mudo = false;
        micLigado = false;
        nomePc = "";
        ipPc = null;
        nivel = 0f;
        if (socketDescoberta != null) socketDescoberta.close();
        if (socketOuvir != null) socketOuvir.close();
    }

    // ---------- descoberta do PC na rede ----------

    private void iniciarDescoberta() {
        threadDescoberta = new Thread(() -> {
            try {
                socketDescoberta = new DatagramSocket(PORTA_DESCOBERTA);
                socketDescoberta.setBroadcast(true);
                try {
                    socketDescoberta.setTrafficClass(0xB8); // prioridade voz
                } catch (Exception ignored) {
                }
                socketDescoberta.setSoTimeout(1000);
                // hello montado a cada envio, com a qualidade atual
                InetAddress broadcast = InetAddress.getByName("255.255.255.255");
                byte[] buffer = new byte[1024];
                long ultimoHello = 0;
                while (ativo) {
                    long agora = System.currentTimeMillis();
                    if (ouvindo && agora - ultimoHello > 2000) {
                        ultimoHello = agora;
                        try {
                            int volCelular = 100;
                            try {
                                android.media.AudioManager am =
                                        (android.media.AudioManager)
                                                getSystemService(AUDIO_SERVICE);
                                int maximo = am.getStreamMaxVolume(
                                        android.media.AudioManager.STREAM_MUSIC);
                                int atual = am.getStreamVolume(
                                        android.media.AudioManager.STREAM_MUSIC);
                                if (maximo > 0) volCelular = atual * 100 / maximo;
                            } catch (Exception ignored) {
                            }
                            byte[] hello = ("AUDIO_PC_HELLO qualidade=" + qualidadeEfetiva
                                    + " volume=" + volCelular)
                                    .getBytes("UTF-8");
                            socketDescoberta.send(new DatagramPacket(
                                    hello, hello.length, broadcast, PORTA_DESCOBERTA));
                        } catch (Exception ignored) {
                        }
                    }
                    try {
                        DatagramPacket pacote = new DatagramPacket(buffer, buffer.length);
                        socketDescoberta.receive(pacote);
                        String texto = new String(pacote.getData(), 0, pacote.getLength(), "UTF-8");
                        if (texto.startsWith("AUDIO_PC_VOLUME")) {
                            // Volume mandado pelo programinha do PC (0 a 200).
                            try {
                                int pct = Integer.parseInt(
                                        texto.substring("AUDIO_PC_VOLUME".length()).trim());
                                aplicarVolume(pct);
                            } catch (Exception ignored) {
                            }
                        }
                        if (texto.startsWith("AUDIO_PC_OK")) {
                            ipPc = pacote.getAddress();
                            ultimoContatoPc = System.currentTimeMillis();
                            String resto = texto.substring("AUDIO_PC_OK".length()).trim();
                            for (String parte : resto.split(" ")) {
                                if (parte.startsWith("volume=")) {
                                    try {
                                        int pct = Integer.parseInt(
                                                parte.substring("volume=".length()));
                                        aplicarVolume(pct);
                                    } catch (Exception ignored) {
                                    }
                                }
                            }
                            for (String parte : resto.split(" ")) {
                                if (parte.startsWith("mac=")) {
                                    getSharedPreferences("audioeco", MODE_PRIVATE)
                                            .edit()
                                            .putString("macPc",
                                                    parte.substring(4))
                                            .apply();
                                }
                            }
                            String nome = resto.replaceAll(" volume=\\d+", "")
                                    .replaceAll(" mac=[0-9a-fA-F]+", "").trim();
                            if (nome.isEmpty()) nome = ipPc.getHostAddress();
                            if (!nome.equals(nomePc)) {
                                nomePc = nome;
                                mostrarNotificacao(); // texto acompanha a conexao
                                AudioWidget.atualizar(AudioService.this);
                            }
                        }
                    } catch (Exception ignored) {
                        // timeout de 1s: volta e manda HELLO de novo
                    }
                    if (ipPc != null && System.currentTimeMillis() - ultimoContatoPc > 8000) {
                        ipPc = null;
                        nomePc = "";
                        mostrarNotificacao();
                    }
                }
            } catch (Exception ignored) {
            }
        }, "descoberta");
        threadDescoberta.start();
    }

    // ---------- qualidade automatica ----------

    private void iniciarMonitorQualidade() {
        new Thread(() -> {
            String[] degraus = {"baixa", "media", "alta"};
            long recebidosAntes = 0;
            long perdidosAntes = 0;
            int janelasLimpas = 0;
            long ultimaTroca = 0;
            int ciclosWidget = 0;
            while (ativo) {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    break;
                }
                if (!nomePc.isEmpty()) jaConectou = true;
                // Configuracao desligada: desconectou, fica offline.
                if (ouvindo && jaConectou && nomePc.isEmpty()
                        && !getSharedPreferences("audioeco", MODE_PRIVATE)
                                .getBoolean("procurarPc", true)) {
                    ouvindo = false;
                    jaConectou = false;
                    mostrarNotificacao();
                    AudioWidget.atualizar(AudioService.this);
                }
                // 10 min procurando sem achar o PC: desiste e pausa,
                // pra nao ficar a noite toda gastando bateria.
                if (ouvindo && nomePc.isEmpty()) {
                    if (procurandoDesde == 0) {
                        procurandoDesde = System.currentTimeMillis();
                    } else if (System.currentTimeMillis() - procurandoDesde
                            > 10 * 60_000) {
                        ouvindo = false;
                        procurandoDesde = 0;
                        mostrarNotificacao();
                        AudioWidget.atualizar(AudioService.this);
                    }
                } else {
                    procurandoDesde = 0;
                }
                // 55 min conectado sem som nenhum: pausa sozinho e solta
                // o PC pra suspender (captura aberta segura o Windows).
                if (ouvindo && ultimoSom > 0
                        && System.currentTimeMillis() - ultimoSom > 55 * 60_000) {
                    ouvindo = false;
                    pausadoPorSilencio = true;
                    mostrarNotificacao();
                    AudioWidget.atualizar(AudioService.this);
                }
                // Bateria do fone Bluetooth: reler a cada 30 s, o aviso
                // do sistema nem sempre chega (MIUI).
                if (++ciclosWidget >= 6) {
                    ciclosWidget = 0;
                    AudioWidget.atualizar(AudioService.this);
                }
                if (!"auto".equals(qualidade)) {
                    qualidadeEfetiva = qualidade; // manual: obedece a tela
                    recebidosAntes = pacotesRecebidos;
                    perdidosAntes = pacotesPerdidos;
                    continue;
                }
                long recebidos = pacotesRecebidos - recebidosAntes;
                long perdidos = pacotesPerdidos - perdidosAntes;
                recebidosAntes = pacotesRecebidos;
                perdidosAntes = pacotesPerdidos;
                long total = recebidos + perdidos;
                if (!ouvindo || total < 100) continue; // sem som, sem decisao
                double perda = (double) perdidos / total;
                int degrau = java.util.Arrays.asList(degraus).indexOf(qualidadeEfetiva);
                long agora = System.currentTimeMillis();
                if (perda > 0.015 && degrau > 0 && agora - ultimaTroca > 10000) {
                    qualidadeEfetiva = degraus[degrau - 1]; // desce um degrau
                    ultimaTroca = agora;
                    janelasLimpas = 0;
                } else if (perda < 0.003) {
                    janelasLimpas++;
                    // 30 s limpos: tenta subir um degrau (sem ficar oscilando).
                    if (janelasLimpas >= 6 && degrau < 2 && agora - ultimaTroca > 10000) {
                        qualidadeEfetiva = degraus[degrau + 1];
                        ultimaTroca = agora;
                        janelasLimpas = 0;
                    }
                } else {
                    janelasLimpas = 0;
                }
            }
        }, "qualidade-auto").start();
    }

    // ---------- PC -> celular (ouvir) ----------

    // Buffer de jitter: guarda alguns pacotes para absorver a variacao da
    // Wi-Fi, toca na ordem do numero de sequencia, disfarca pacote perdido
    // repetindo o anterior mais baixo, limita o atraso pulando pacotes se
    // acumular demais e corrige a deriva de relogio PC x celular tirando ou
    // repetindo 1 frame de vez em quando (inaudivel).
    private void iniciarOuvir() {
        ouvindo = true;
        pausadoPorSilencio = false;
        ultimoSom = System.currentTimeMillis();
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
                    int taxa = ((buffer[8] & 0xFF) << 24) | ((buffer[9] & 0xFF) << 16)
                            | ((buffer[10] & 0xFF) << 8) | (buffer[11] & 0xFF);
                    int canais = buffer[12] & 0xFF;
                    byte[] pcm = Arrays.copyOfRange(buffer, CABECALHO, tam);
                    pacotesRecebidos++;
                    float medido = medirNivel(pcm);
                    nivel = nivel * 0.6f + medido * 0.4f;
                    if (medido > 0.02f) ultimoSom = System.currentTimeMillis();
                    synchronized (trava) {
                        if (taxa != taxaAtual || canais != canaisAtual) {
                            taxaAtual = taxa;
                            canaisAtual = canais;
                            fila.clear(); // formato novo: descarta o velho
                        }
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
            int taxaTocador = 0;
            int canaisTocador = 0;
            try {

                long esperado = -1;
                byte[] ultimo = null;
                while (ativo && ouvindo) {
                    byte[] pcm = null;
                    synchronized (trava) {
                        // Espera encher a reserva antes de comecar (e ao reconectar).
                        while (ativo && ouvindo && fila.size() < alvoPacotes()) {
                            trava.wait(200);
                        }
                        if (!ativo || !ouvindo) break;
                        if (esperado < 0 || !fila.containsKey(esperado)) {
                            long primeiro = fila.firstKey();
                            // Salto grande = PC reiniciou ou atraso demais: ressincroniza.
                            if (esperado < 0 || Math.abs(primeiro - esperado) > maxPacotes()) {
                                esperado = primeiro;
                            }
                        }
                        if (fila.size() > maxPacotes()) {
                            // Acumulou: pula os mais antigos p/ o atraso nao crescer.
                            while (fila.size() > alvoPacotes() + 2) fila.pollFirstEntry();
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
                        pcm = ultimo != null ? atenuar(ultimo)
                                : new byte[taxaAtual / 100 * canaisAtual * 2];
                    } else {
                        ultimo = pcm;
                    }
                    esperado++;
                    if (tocador == null || taxaTocador != taxaAtual
                            || canaisTocador != canaisAtual) {
                        if (tocador != null) {
                            try { tocador.stop(); } catch (Exception ignored) { }
                            tocador.release();
                        }
                        taxaTocador = taxaAtual;
                        canaisTocador = canaisAtual;
                        tocador = criarTocador(taxaTocador, canaisTocador);
                        tocador.play();
                    }
                    // Deriva: reserva cheia demais tira 1 frame; vazia repete 1.
                    int naFila;
                    synchronized (trava) { naFila = fila.size(); }
                    tocador.setVolume(mudo ? 0f : Math.min(1f, volume));
                    if (!mudo && volume > 1f) pcm = amplificar(pcm, volume);
                    int frameBytes = canaisAtual * 2;
                    if (naFila > alvoPacotes() + 3 && pcm.length > frameBytes * 2) {
                        tocador.write(pcm, frameBytes, pcm.length - frameBytes);
                    } else if (naFila < alvoPacotes() - 2 && pcm.length >= frameBytes) {
                        tocador.write(pcm, 0, frameBytes);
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

    /** Ganho acima de 100%: multiplica as amostras com teto (pode distorcer). */
    private static byte[] amplificar(byte[] pcm, float ganho) {
        byte[] saida = new byte[pcm.length];
        for (int i = 0; i + 1 < pcm.length; i += 2) {
            int amostra = (pcm[i] & 0xFF) | (pcm[i + 1] << 8);
            int ampliada = Math.round(amostra * ganho);
            ampliada = Math.max(-32768, Math.min(32767, ampliada));
            saida[i] = (byte) (ampliada & 0xFF);
            saida[i + 1] = (byte) ((ampliada >> 8) & 0xFF);
        }
        return saida;
    }

    /** Volume vindo do PC: mexe no volume de midia do celular (0-100%)
     *  e acima de 100% amplifica dentro do app. */
    private void aplicarVolume(int pct) {
        pct = Math.max(0, Math.min(200, pct));
        volumePct = pct;
        // Ate 100% quem manda e o volume do celular; acima, ganho no app.
        volume = pct <= 100 ? 1f : pct / 100f;
        try {
            android.media.AudioManager audio = (android.media.AudioManager)
                    getSystemService(AUDIO_SERVICE);
            int maximo = audio.getStreamMaxVolume(
                    android.media.AudioManager.STREAM_MUSIC);
            int alvo = Math.round(Math.min(pct, 100) / 100f * maximo);
            audio.setStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC, alvo, 0);
        } catch (Exception ignored) {
        }
        getSharedPreferences("audioeco", MODE_PRIVATE)
                .edit().putInt("volume", Math.min(100, pct)).apply();
    }

    private static AudioTrack criarTocador(int taxa, int canais) {
        int mascara = canais == 1 ? AudioFormat.CHANNEL_OUT_MONO
                : AudioFormat.CHANNEL_OUT_STEREO;
        int minimo = AudioTrack.getMinBufferSize(taxa, mascara,
                AudioFormat.ENCODING_PCM_16BIT);
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(taxa)
                        .setChannelMask(mascara)
                        .build())
                .setBufferSizeInBytes(Math.max(minimo, taxa / 100 * canais * 2 * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
    }

    private static float medirNivel(byte[] pcm) {
        long soma = 0;
        int amostras = 0;
        for (int i = 0; i + 1 < pcm.length; i += 8) {
            int amostra = (short) ((pcm[i] & 0xFF) | (pcm[i + 1] << 8));
            soma += (long) amostra * amostra;
            amostras++;
        }
        if (amostras == 0) return 0f;
        double rms = Math.sqrt((double) soma / amostras) / 32768.0;
        return (float) Math.min(1.0, rms * 2.2);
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

    // Barrinhas da notificacao dancando conforme o som (tipo equalizador).
    private void iniciarOndaNotificacao() {
        new Thread(() -> {
            while (ativo) {
                try {
                    Thread.sleep(120);
                } catch (InterruptedException e) {
                    break;
                }
                System.arraycopy(historicoNivel, 1, historicoNivel, 0,
                        historicoNivel.length - 1);
                historicoNivel[historicoNivel.length - 1] = ouvindo ? nivel : 0f;
                if (!ouvindo) nivel *= 0.8f;
            }
        }, "onda-notificacao").start();
    }


    private Notification criarNotificacao() {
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

        String texto = !ouvindo
                ? (pausadoPorSilencio ? "Pausado por silêncio" : "Pausado")
                : nomePc.isEmpty() ? "Procurando o PC na Wi-Fi..."
                : "Conectado: " + nomePc;
        return new Notification.Builder(this, canalId)
                .setContentTitle("Audio Eco")
                .setContentText(texto)
                .setSmallIcon(R.drawable.ic_notificacao)
                .setContentIntent(abrirPendente)
                .addAction(new Notification.Action.Builder(
                        null, "Parar", pararPendente).build())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void mostrarNotificacao() {
        Notification notificacao = criarNotificacao();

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
