#!/usr/bin/env python3
"""
Audio PC <-> Celular (uso pessoal, rede Wi-Fi de casa)

Dois sentidos, sem conta e sem servidor:
  1) PC -> celular : captura o som que o Windows esta tocando
                     (WASAPI loopback) e manda por UDP para o celular tocar.
  2) Celular -> PC : recebe o microfone do celular por UDP e toca no
                     "CABLE Input" (VB-CABLE), para Discord/jogo escolherem
                     "CABLE Output" como microfone. Sem VB-CABLE instalado,
                     toca na caixa de som padrao so para teste (da eco).

Motor de audio: biblioteca SoundCard (WASAPI direto). A primeira versao
usava PyAudioWPatch/PortAudio, que no PC do Michel nao enxergou nenhuma
saida de audio (erro -9996 e lista vazia, 2026-12-21).

Protocolo (simples de proposito):
  Pacote UDP = cabecalho de 16 bytes + PCM 16-bit little-endian.
  Cabecalho: magic "AUPC" | seq (u32) | taxa (u32) | canais (u8) |
             reservado (u8) | frames (u16)   -- tudo big-endian no cabecalho.
  Portas: 50004 descoberta | 50005 som do PC | 50006 microfone do celular.

Uso:
  py audio_pc.py              # espera o celular se anunciar na rede
  py audio_pc.py --celular 192.168.0.50
  py audio_pc.py --listar     # lista caixas/microfones e sai
  py audio_pc.py --dispositivo Realtek   # forca a saida para ouvir
  py audio_pc.py --sem-mic    # so PC -> celular
  py audio_pc.py --sem-som    # so microfone do celular -> PC
  py audio_pc.py --bandeja    # sem janela: icone na bandeja do Windows
"""

import argparse
import queue
import socket
import struct
import sys
import threading
import time

try:
    import numpy as np
    import soundcard as sc
except ImportError:
    print("Faltam as bibliotecas de audio. Rode primeiro:")
    print("  py -m pip install -r requirements.txt")
    sys.exit(1)

MAGIC = b"AUPC"
HEADER = struct.Struct("!4sIIBBH")  # 16 bytes
PORTA_DESCOBERTA = 50004
PORTA_SOM_PC = 50005
PORTA_MIC_CELULAR = 50006
TAXA = 48000
FRAMES_POR_PACOTE = 480  # 10 ms a 48 kHz: atraso baixo sem pacote gigante
HELLO = b"AUDIO_PC_HELLO"
OK = b"AUDIO_PC_OK"
IMPROVAVEIS = ("hdmi", "monitor", "bluetooth", "cable input")


def ip_local() -> str:
    """IP deste PC na rede de casa (para mostrar na tela)."""
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80))
        return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        s.close()


def inicializar_com() -> None:
    """WASAPI usa COM; cada thread que mexe com audio precisa inicializar."""
    if sys.platform == "win32":
        try:
            import ctypes
            ctypes.windll.ole32.CoInitialize(None)
        except Exception:
            pass


QUALIDADES = ("alta", "media", "baixa")


def converter_qualidade(dados, qualidade: str):
    """Converte a captura estereo 48 kHz para a qualidade pedida pelo app.

    alta: 48 kHz estereo (1,5 Mbps) | media: 48 kHz mono (metade)
    baixa: 24 kHz mono (um quarto) -- menos rede, menos pacote perdido.
    Retorna (pcm_bytes, taxa, canais, frames).
    """
    if qualidade == "media":
        mono = dados.mean(axis=1, keepdims=True)
        return (np.clip(mono, -1.0, 1.0) * 32767).astype("<i2").tobytes(), TAXA, 1, len(mono)
    if qualidade == "baixa":
        mono = dados.mean(axis=1)
        pares = mono[: len(mono) // 2 * 2].reshape(-1, 2).mean(axis=1, keepdims=True)
        return (np.clip(pares, -1.0, 1.0) * 32767).astype("<i2").tobytes(), TAXA // 2, 1, len(pares)
    return (np.clip(dados, -1.0, 1.0) * 32767).astype("<i2").tobytes(), TAXA, 2, len(dados)


class Estado:
    def __init__(self):
        self.celular_ip = None
        self.ultimo_hello = 0.0  # ultimo anuncio do celular
        self.volume_celular = None  # None = ainda nao mexeu; celular manda
        self.volume_reportado = 100  # volume que o celular contou no hello
        self.qualidade = "alta"
        self.parar = threading.Event()
        self.pacotes_som = 0         # enviados ao celular
        self.pacotes_capturados = 0  # capturados do Windows (mesmo sem celular)
        self.pacotes_mic = 0
        self.pacotes_descartados = 0
        self.historico: dict[int, bytes] = {}  # ultimos pacotes, p/ reenvio  # fila de envio cheia (Wi-Fi engasgou)


def listar_dispositivos() -> None:
    inicializar_com()
    print("Caixas de som / fones (saidas):")
    for caixa in sc.all_speakers():
        print(f"  {caixa.name}")
    print("Loopbacks (ouvir o que a saida toca):")
    for mic in sc.all_microphones(include_loopback=True):
        if mic.isloopback:
            print(f"  {mic.name}")
    print("Microfones:")
    for mic in sc.all_microphones():
        print(f"  {mic.name}")
    try:
        print(f"Saida padrao do Windows: {sc.default_speaker().name}")
    except Exception as erro:
        print(f"Sem saida padrao valida: {erro}")


def escolher_caixa(trecho: str = ""):
    """Caixa/fone que vamos ouvir: a pedida, a padrao, ou a primeira comum."""
    caixas = sc.all_speakers()
    if not caixas:
        raise RuntimeError(
            "nenhuma caixa de som encontrada. Confira em Configuracoes > "
            "Sistema > Som se ha uma saida ligada e escolhida.")
    print("Saidas que posso ouvir:")
    for caixa in caixas:
        print(f"  {caixa.name}")
    if trecho:
        for caixa in caixas:
            if trecho.lower() in caixa.name.lower():
                return caixa
        raise RuntimeError(f"nenhuma saida com '{trecho}' no nome (veja a lista acima).")
    # Desenho do Michel: o som do PC vai para a caixa virtual CABLE Input
    # e e ela que a gente ouve, mesmo se outro instalador mudar o padrao.
    for caixa in caixas:
        if "cable input" in caixa.name.lower():
            return caixa
    try:
        return sc.default_speaker()
    except Exception:
        comuns = [c for c in caixas
                  if not any(x in c.name.lower() for x in IMPROVAVEIS)]
        return (comuns or caixas)[0]


def loopback_da_caixa(caixa):
    """Microfone virtual que ouve o que essa caixa toca."""
    for mic in sc.all_microphones(include_loopback=True):
        if mic.isloopback and (mic.name == caixa.name or caixa.name in mic.name):
            return mic
    return sc.get_microphone(caixa.name, include_loopback=True)



# ---------- controle remoto (mouse, teclado, atalhos) ----------

_ENTRADA_CACHE = None


def _enviar_entrada(entradas):
    """SendInput do Windows via ctypes, sem biblioteca nova."""
    global _ENTRADA_CACHE
    import ctypes
    if _ENTRADA_CACHE is not None:
        MOUSEINPUT, KEYBDINPUT, ENTRADA, user32 = _ENTRADA_CACHE
        lista = []
        for tipo, dados in entradas:
            e = ENTRADA()
            e.type = tipo
            if tipo == 0:
                e.mi = MOUSEINPUT(*dados)
            else:
                e.ki = KEYBDINPUT(*dados)
            lista.append(e)
        arr = (ENTRADA * len(lista))(*lista)
        user32.SendInput(len(lista), arr, ctypes.sizeof(ENTRADA))
        return

    class MOUSEINPUT(ctypes.Structure):
        _fields_ = [("dx", ctypes.c_long), ("dy", ctypes.c_long),
                    ("mouseData", ctypes.c_ulong), ("dwFlags", ctypes.c_ulong),
                    ("time", ctypes.c_ulong), ("dwExtraInfo", ctypes.POINTER(ctypes.c_ulong))]

    class KEYBDINPUT(ctypes.Structure):
        _fields_ = [("wVk", ctypes.c_ushort), ("wScan", ctypes.c_ushort),
                    ("dwFlags", ctypes.c_ulong), ("time", ctypes.c_ulong),
                    ("dwExtraInfo", ctypes.POINTER(ctypes.c_ulong))]

    class ENTRADA(ctypes.Structure):
        class _U(ctypes.Union):
            _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT)]
        _anonymous_ = ("u",)
        _fields_ = [("type", ctypes.c_ulong), ("u", _U)]

    lista = []
    for tipo, dados in entradas:
        e = ENTRADA()
        e.type = tipo
        if tipo == 0:
            e.mi = MOUSEINPUT(*dados)
        else:
            e.ki = KEYBDINPUT(*dados)
        lista.append(e)
    arr = (ENTRADA * len(lista))(*lista)
    _ENTRADA_CACHE = (MOUSEINPUT, KEYBDINPUT, ENTRADA, ctypes.windll.user32)
    ctypes.windll.user32.SendInput(len(lista), arr, ctypes.sizeof(ENTRADA))


_brilho_alvo = [None]
_brilho_rodando = [False]
import threading as _threading
_brilho_trava = _threading.Lock()


def _ajustar_brilho(passo: int) -> None:
    """Junta toques seguidos e aplica uma vez so, sem abrir
    um PowerShell por toque."""
    with _brilho_trava:
        if _brilho_alvo[0] is None:
            _brilho_alvo[0] = passo
        else:
            _brilho_alvo[0] += passo
        if _brilho_rodando[0]:
            return
        _brilho_rodando[0] = True

    def aplicar() -> None:
        import subprocess
        import time
        while True:
            time.sleep(0.35)  # espera os toques seguidos juntarem
            with _brilho_trava:
                total = _brilho_alvo[0] or 0
                _brilho_alvo[0] = None
                if not total:
                    _brilho_rodando[0] = False
                    return
            script = (
                "$atual = (Get-WmiObject -Namespace root/WMI "
                "-Class WmiMonitorBrightness).CurrentBrightness; "
                f"$novo = [Math]::Max(0, [Math]::Min(100, "
                f"$atual + {total})); "
                "(Get-WmiObject -Namespace root/WMI "
                "-Class WmiMonitorBrightnessMethods)"
                ".WmiSetBrightness(1, $novo) | Out-Null")
            subprocess.run(
                ["powershell", "-NoProfile", "-WindowStyle", "Hidden",
                 "-Command", script],
                creationflags=0x08000000)  # CREATE_NO_WINDOW

    _threading.Thread(target=aplicar, daemon=True).start()


def executar_comando(texto: str) -> None:
    """Comandos vindos da tela Controle do PC do app."""
    partes = texto.split(" ", 2)
    if len(partes) < 2:
        return
    acao = partes[1]
    resto = partes[2] if len(partes) > 2 else ""
    try:
        if acao == "mouse":
            dx, dy = (int(float(v)) for v in resto.split()[:2])
            _enviar_entrada([(0, (dx, dy, 0, 0x0001, 0, None))])
        elif acao == "clique":
            _enviar_entrada([(0, (0, 0, 0, 0x0002, 0, None)),
                             (0, (0, 0, 0, 0x0004, 0, None))])
        elif acao == "clique_segurar":
            _enviar_entrada([(0, (0, 0, 0, 0x0002, 0, None))])
        elif acao == "clique_soltar":
            _enviar_entrada([(0, (0, 0, 0, 0x0004, 0, None))])
        elif acao == "clique_direito":
            _enviar_entrada([(0, (0, 0, 0, 0x0008, 0, None)),
                             (0, (0, 0, 0, 0x0010, 0, None))])
        elif acao == "rolagem":
            _enviar_entrada([(0, (0, 0, int(float(resto)) & 0xFFFFFFFF,
                                  0x0800, 0, None))])
        elif acao == "tecla":
            codigos = {"ENTER": 0x0D, "ESC": 0x1B, "ESPACO": 0x20,
                       "APAGAR": 0x08, "TAB": 0x09, "F11": 0x7A, "F": 0x46,
                       "CIMA": 0x26, "BAIXO": 0x28, "ESQUERDA": 0x25,
                       "DIREITA": 0x27, "ALT_TAB": None,
                       "WIN": 0x5B, "CTRL": 0x11, "SHIFT": 0x10, "ALT": 0x12,
                       "MIDIA_PLAY": 0xB3, "MIDIA_PROXIMA": 0xB0,
                       "MIDIA_ANTERIOR": 0xB1, "MIDIA_MUDO": 0xAD,
                       "MIDIA_VOLUME": 0xAF}
            if resto == "ALT_TAB":
                _enviar_entrada([(1, (0x12, 0, 0, 0, None)),
                                 (1, (0x09, 0, 0, 0, None)),
                                 (1, (0x09, 0, 2, 0, None)),
                                 (1, (0x12, 0, 2, 0, None))])
            elif resto in codigos and codigos[resto]:
                vk = codigos[resto]
                _enviar_entrada([(1, (vk, 0, 0, 0, None)),
                                 (1, (vk, 0, 2, 0, None))])
        elif acao == "texto":
            entradas = []
            for caractere in resto:
                entradas.append((1, (0, ord(caractere), 0x0004, 0, None)))
                entradas.append((1, (0, ord(caractere), 0x0006, 0, None)))
            if entradas:
                _enviar_entrada(entradas)
        elif acao == "atalho":
            import subprocess
            if resto == "suspender":
                import ctypes
                ctypes.windll.powrprof.SetSuspendState(0, 1, 0)
            elif resto == "desligar":
                subprocess.Popen(["shutdown", "/s", "/t", "30"])
            elif resto == "cancelar_desligar":
                subprocess.Popen(["shutdown", "/a"])
            elif resto == "bloquear":
                import ctypes
                ctypes.windll.user32.LockWorkStation()
            elif resto in ("brilho_mais", "brilho_menos"):
                passo = 10 if resto == "brilho_mais" else -10
                _ajustar_brilho(passo)
            elif resto == "youtube":
                subprocess.Popen(["cmd", "/c", "start", "",
                                  "https://www.youtube.com"])
    except Exception as erro:
        print(f"\nErro no comando {acao}: {erro}")


import queue as _queue
_fila_comandos = _queue.Queue()


def _thread_comandos() -> None:
    while True:
        texto = _fila_comandos.get()
        # Junta movimentos de mouse acumulados num so (sem travar).
        if " mouse " in texto:
            dx = dy = 0
            atual = texto
            while True:
                partes = atual.split()
                try:
                    dx += int(float(partes[2])); dy += int(float(partes[3]))
                except (IndexError, ValueError):
                    break
                try:
                    proximo = _fila_comandos.get_nowait()
                except _queue.Empty:
                    break
                if " mouse " not in proximo:
                    executar_comando(f"AUDIO_PC_CMD mouse {dx} {dy}")
                    texto = proximo
                    dx = dy = 0
                    break
                atual = proximo
            if dx or dy:
                executar_comando(f"AUDIO_PC_CMD mouse {dx} {dy}")
                continue
        executar_comando(texto)


threading.Thread(target=_thread_comandos, daemon=True).start()


def thread_descoberta(estado: Estado) -> None:
    """O celular manda HELLO em broadcast; a gente aprende o IP dele."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(("", PORTA_DESCOBERTA))
    sock.settimeout(1.0)
    while not estado.parar.is_set():
        try:
            dados, endereco = sock.recvfrom(1024)
        except socket.timeout:
            continue
        except OSError:
            break
        if dados.startswith(b"AUDIO_PC_CMD"):
            _fila_comandos.put(dados.decode("utf-8", "ignore"))
            continue
        if dados.startswith(HELLO):
            for parte in dados.decode("utf-8", "ignore").split():
                if parte.startswith("volume="):
                    try:
                        estado.volume_reportado = max(
                            0, min(100, int(parte.split("=", 1)[1])))
                    except ValueError:
                        pass
                if parte.startswith("qualidade="):
                    pedida = parte.split("=", 1)[1]
                    if pedida in QUALIDADES and pedida != estado.qualidade:
                        estado.qualidade = pedida
                        print(f"\nQualidade pedida pelo app: {pedida}")
            if time.time() - estado.ultimo_hello > 8:
                estado.volume_celular = None  # reconectou: celular manda
            estado.ultimo_hello = time.time()
            if estado.celular_ip != endereco[0]:
                estado.celular_ip = endereco[0]
                print(f"\nCelular encontrado: {endereco[0]}")
            try:
                import uuid as _uuid
                _mac = "%012x" % _uuid.getnode()
                sock.sendto(OK + b" " + socket.gethostname().encode()
                            + b" mac=" + _mac.encode(),
                            endereco)
            except OSError:
                pass
    sock.close()


def thread_som_pc(estado: Estado, trecho: str = "") -> None:
    """Captura o som do Windows e manda para o celular."""
    inicializar_com()
    caixa = escolher_caixa(trecho)
    loopback = loopback_da_caixa(caixa)
    print(f"PC -> celular: ouvindo '{caixa.name}' ({TAXA} Hz, 2 canais)")
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    # Fila de envio maior: absorve engasgo da Wi-Fi sem estourar (WinError 10055).
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 512 * 1024)
    try:
        sock.setsockopt(socket.IPPROTO_IP, socket.IP_TOS, 0xB8)  # prioridade voz
    except OSError:
        pass
    seq = 0
    # So abre a captura enquanto o celular esta ouvindo (HELLO recente).
    # Captura aberta o tempo todo faz o Windows nao suspender sozinho
    # ("audio em uso"); soltando, o PC dorme normal quando ninguem ouve.
    while not estado.parar.is_set():
        if time.time() - estado.ultimo_hello > 10:
            time.sleep(0.5)
            continue
        print("Celular ouvindo: captura aberta.")
        # 2 canais sempre: WASAPI grava lixo se pedir 1 canal so.
        with loopback.recorder(samplerate=TAXA, channels=2,
                               blocksize=FRAMES_POR_PACOTE) as gravador:
            while not estado.parar.is_set():
                if time.time() - estado.ultimo_hello > 10:
                    break
                dados = gravador.record(numframes=FRAMES_POR_PACOTE)
                estado.pacotes_capturados += 1
                if estado.celular_ip:
                    pcm, taxa, canais, frames = converter_qualidade(
                        dados, estado.qualidade)
                    pacote = HEADER.pack(MAGIC, seq, taxa, canais, 0, frames) + pcm
                    try:
                        sock.sendto(pacote, (estado.celular_ip, PORTA_SOM_PC))
                        estado.pacotes_som += 1
                    except OSError:
                        # Fila cheia ou celular sumiu: descarta e continua.
                        estado.pacotes_descartados += 1
                seq = (seq + 1) & 0xFFFFFFFF
        print("Ninguem ouvindo: captura solta (PC pode suspender).")
    sock.close()


def reamostrar_mono(pcm: bytes, taxa_origem: int, taxa_destino: int) -> bytes:
    """Reamostragem linear simples (mono 16-bit), so quando as taxas diferem."""
    if taxa_origem == taxa_destino:
        return pcm
    amostras = struct.unpack(f"<{len(pcm) // 2}h", pcm)
    total_saida = max(1, int(len(amostras) * taxa_destino / taxa_origem))
    saida = []
    for i in range(total_saida):
        pos = i * taxa_origem / taxa_destino
        base = int(pos)
        frac = pos - base
        atual = amostras[min(base, len(amostras) - 1)]
        proxima = amostras[min(base + 1, len(amostras) - 1)]
        saida.append(int(atual + (proxima - atual) * frac))
    return struct.pack(f"<{len(saida)}h", *saida)


def thread_mic_celular(estado: Estado) -> None:
    """Recebe o microfone do celular e toca no CABLE Input (ou na caixa)."""
    inicializar_com()
    caixas = sc.all_speakers()
    # Destino da voz, em ordem: segundo dispositivo virtual (Voicemeeter
    # AUX ou CABLE-A) para nao misturar no som capturado; o CABLE Input
    # so serve se houver outra caixa para a captura.
    cabo = None
    for trecho in ("voicemeeter aux input", "cable-a input", "cable input"):
        cabo = next((c for c in caixas if trecho in c.name.lower()), None)
        if cabo is not None:
            break
    if cabo is not None:
        destino, eh_cabo = cabo, True
    elif caixas:
        try:
            destino = sc.default_speaker()
        except Exception:
            destino = caixas[0]
        eh_cabo = False
    else:
        raise RuntimeError("nenhuma caixa de som encontrada para tocar o microfone.")
    # PC sem caixa/fone: o unico "alto-falante" e o cabo virtual, que ja e
    # a fonte da captura. Tocar o microfone nele misturaria a voz no som
    # capturado; entao recebe e conta, mas nao toca (falta o 2o virtual).
    sem_tocar = eh_cabo and len(caixas) == 1
    if sem_tocar:
        print("Celular -> PC: so ha o cabo virtual (sem caixa/fone no PC). "
              "Microfone recebido e contado, mas nao tocado para nao misturar "
              "a voz no som capturado. Isso se resolve com um segundo "
              "dispositivo virtual na etapa do microfone.")
    elif eh_cabo:
        mic_nos_apps = ("Voicemeeter Out B1" if "voicemeeter" in destino.name.lower()
                        else "CABLE-A Output" if "cable-a" in destino.name.lower()
                        else "CABLE Output")
        print(f"Celular -> PC: microfone vai para '{destino.name}'. "
              f"No Discord/jogo escolha '{mic_nos_apps}' como microfone.")
    else:
        print(f"Celular -> PC: VB-CABLE nao encontrado; tocando em '{destino.name}' "
              "so para teste (pode dar eco). Instale o VB-CABLE para virar microfone.")

    fila: "queue.Queue[bytes]" = queue.Queue(maxsize=12)  # ~120 ms de folga

    def receber():
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.bind(("", PORTA_MIC_CELULAR))
        sock.settimeout(1.0)
        while not estado.parar.is_set():
            try:
                pacote, _ = sock.recvfrom(65535)
            except socket.timeout:
                continue
            except OSError:
                break
            if len(pacote) <= HEADER.size or not pacote.startswith(MAGIC):
                continue
            _, _, taxa, canais, _, _ = HEADER.unpack(pacote[: HEADER.size])
            pcm = pacote[HEADER.size :]
            if canais == 2:  # fica so com o canal esquerdo
                amostras = struct.unpack(f"<{len(pcm) // 2}h", pcm)
                pcm = struct.pack(f"<{len(amostras[::2])}h", *amostras[::2])
            pcm = reamostrar_mono(pcm, taxa, TAXA)
            estado.pacotes_mic += 1
            if fila.full():
                try:
                    fila.get_nowait()  # descarta o mais velho: atraso nao acumula
                except queue.Empty:
                    pass
            fila.put(pcm)
        sock.close()

    threading.Thread(target=receber, daemon=True).start()
    if sem_tocar:
        while not estado.parar.is_set():
            try:
                fila.get(timeout=0.5)
            except queue.Empty:
                pass
        return
    silencio = np.zeros((FRAMES_POR_PACOTE, 2), dtype=np.float32)
    # Saida so abre quando chega voz do celular; aberta tocando silencio
    # o tempo todo, o Windows nao suspende ("fluxo de audio em uso").
    while not estado.parar.is_set():
        try:
            primeiro = fila.get(timeout=0.5)
        except queue.Empty:
            continue
        with destino.player(samplerate=TAXA, channels=2,
                            blocksize=FRAMES_POR_PACOTE) as tocador:
            pendente = primeiro
            ultimo_pacote = time.time()
            while not estado.parar.is_set():
                if pendente is not None:
                    mono = (np.frombuffer(pendente, dtype="<i2")
                            .astype(np.float32) / 32768.0)
                    tocador.play(np.column_stack([mono, mono]))
                    pendente = None
                    ultimo_pacote = time.time()
                    continue
                try:
                    pendente = fila.get(timeout=0.5)
                except queue.Empty:
                    if time.time() - ultimo_pacote > 10:
                        break  # solta a saida: PC pode suspender
                    tocador.play(silencio)


def rodar_bandeja(estado: Estado) -> bool:
    """Icone na bandeja (perto do relogio), sem janela preta.

    Retorna False se faltarem pystray/Pillow (ai o main segue no terminal).
    """
    try:
        import pystray
        from PIL import Image, ImageDraw
    except ImportError:
        return False

    imagem = Image.new("RGB", (64, 64), (11, 18, 32))
    desenho = ImageDraw.Draw(imagem)
    for x, altura, cor in ((14, 20, (16, 185, 129)),
                           (27, 40, (34, 195, 170)),
                           (40, 20, (37, 99, 235))):
        desenho.rounded_rectangle(
            [x, 32 - altura // 2, x + 9, 32 + altura // 2], radius=4, fill=cor)

    def status(_icone=None, _item=None):
        if estado.celular_ip:
            return f"Audio Eco: conectado ({estado.qualidade})"
        return "Audio Eco: esperando o celular"

    def sair(icone, _item):
        estado.parar.set()
        icone.stop()

    def enviar_volume():
        if estado.celular_ip:
            try:
                sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                sock.sendto(
                    f"AUDIO_PC_VOLUME {estado.volume_celular}".encode(),
                    (estado.celular_ip, PORTA_DESCOBERTA))
                sock.close()
            except OSError:
                pass

    def mandar_volume(delta):
        def acao(_icone=None, _item=None):
            atual = estado.volume_celular
            if atual is None:
                atual = estado.volume_reportado
            estado.volume_celular = max(0, min(200, atual + delta))
            enviar_volume()
        return acao

    def abrir_barra_volume(_icone=None, _item=None):
        def janela():
            try:
                import tkinter as tk
            except ImportError:
                return
            raiz = tk.Tk()
            raiz.title("Audio Eco — volume do celular")
            raiz.resizable(False, False)
            inicial = estado.volume_celular or estado.volume_reportado
            rotulo = tk.Label(raiz, text=f"{inicial}%",
                              font=("Segoe UI", 16, "bold"))
            rotulo.pack(pady=(10, 0))

            aberto = {"agora": True}

            def mudou(valor):
                # Abrir a janela nao manda nada: so o arrastar do usuario.
                if aberto["agora"]:
                    aberto["agora"] = False
                    return
                estado.volume_celular = int(float(valor))
                rotulo.config(text=f"{estado.volume_celular}%")
                enviar_volume()

            barra = tk.Scale(raiz, from_=0, to=200, orient="horizontal",
                             length=320, showvalue=False, command=mudou)
            barra.set(inicial)
            barra.pack(padx=16, pady=12)
            raiz.mainloop()

        threading.Thread(target=janela, daemon=True).start()

    def rotulo_volume(_item=None):
        atual = estado.volume_celular
        if atual is None:
            atual = estado.volume_reportado
        return f"Volume do celular: {atual}%"

    icone = pystray.Icon(
        "AudioEco", imagem, "Audio Eco",
        menu=pystray.Menu(
            pystray.MenuItem(status, None, enabled=False),
            pystray.MenuItem(rotulo_volume, None, enabled=False),
            pystray.MenuItem("Volume do celular...", abrir_barra_volume),
            pystray.MenuItem("Volume +10", mandar_volume(10)),
            pystray.MenuItem("Volume -10", mandar_volume(-10)),
            pystray.MenuItem("Sair", sair),
        ))
    def redesenhar_menu():
        while not estado.parar.is_set():
            time.sleep(2)
            try:
                icone.update_menu()
            except Exception:
                pass

    threading.Thread(target=redesenhar_menu, daemon=True).start()
    icone.run()
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description="Audio PC <-> celular (Wi-Fi de casa)")
    parser.add_argument("--celular", help="IP do celular (sem isso, espera ele se anunciar)")
    parser.add_argument("--listar", action="store_true", help="lista dispositivos e sai")
    parser.add_argument("--sem-mic", action="store_true",
                        help="(padrao) so PC -> celular")
    parser.add_argument("--com-mic", action="store_true",
                        help="liga o microfone do celular -> PC")
    parser.add_argument("--sem-som", action="store_true", help="desliga PC -> celular")
    parser.add_argument("--dispositivo", default="",
                        help="trecho do nome da saida para ouvir (ex.: Realtek)")
    parser.add_argument("--bandeja", action="store_true",
                        help="sem janela: icone na bandeja do Windows")
    parser.add_argument("--terminal", action="store_true",
                        help="forca o terminal (o .exe vai pra bandeja sozinho)")
    args = parser.parse_args()

    if args.listar:
        listar_dispositivos()
        return 0

    estado = Estado()
    estado.celular_ip = args.celular
    print("Audio PC <-> Celular")
    print(f"IP deste PC na rede: {ip_local()}")
    if estado.celular_ip:
        print(f"Celular fixo: {estado.celular_ip}")
    else:
        print("Esperando o celular abrir o app na mesma Wi-Fi...")
    print("Se o Windows perguntar do firewall, permita em rede privada.")
    print("Ctrl+C para parar.\n")

    def rodar_seguro(nome, funcao, *argumentos):
        try:
            funcao(*argumentos)
        except Exception as erro:  # mostra o problema sem despejar traceback
            print(f"\nErro em {nome}: {erro}")

    # Uma copia so: segunda abertura sai na hora (duas copias brigam
    # pelo volume e pela captura).
    trava = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        trava.bind(("127.0.0.1", 50007))
    except OSError:
        print("Audio Eco ja esta aberto (bandeja perto do relogio).")
        return 0

    threads = [threading.Thread(target=rodar_seguro,
                                 args=("descoberta", thread_descoberta, estado), daemon=True)]
    if not args.sem_som:
        threads.append(threading.Thread(
            target=rodar_seguro,
            args=("PC -> celular", thread_som_pc, estado, args.dispositivo),
            daemon=True))
    if args.com_mic and not args.sem_mic:
        threads.append(threading.Thread(
            target=rodar_seguro,
            args=("celular -> PC", thread_mic_celular, estado),
            daemon=True))
    for t in threads:
        t.start()

    # O .exe (sem console) mora na bandeja por padrao; --terminal forca texto.
    quer_bandeja = args.bandeja or (
        getattr(sys, "frozen", False) and not args.terminal)
    if quer_bandeja:
        if rodar_bandeja(estado):
            estado.parar.set()
            return 0
        print("Bandeja indisponivel (faltam pystray/Pillow); seguindo no terminal.")

    try:
        while True:
            time.sleep(2)
            captura = "capturando" if estado.pacotes_capturados else "esperando som"
            mic = "ligado" if estado.pacotes_mic else "esperando celular"
            print(f"\rPC: {captura} ({estado.pacotes_capturados} capturados, "
                  f"{estado.pacotes_som} enviados, "
                  f"{estado.pacotes_descartados} descartados) | "
                  f"mic->PC: {mic} ({estado.pacotes_mic} pacotes)   ", end="", flush=True)
    except KeyboardInterrupt:
        print("\nParando...")
        estado.parar.set()
        time.sleep(0.3)
    return 0


if __name__ == "__main__":
    sys.exit(main())
