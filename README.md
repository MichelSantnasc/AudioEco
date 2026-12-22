# Áudio PC ↔ Celular (uso pessoal)

Sistema básico tipo AudioRelay, sem enfeite: sem conta, sem servidor,
só PC e celular na mesma Wi-Fi de casa.

## Os dois sentidos

- **PC → celular**: o programinha do PC captura o som que o Windows está
  tocando (WASAPI loopback) e manda por UDP; o app do celular toca.
- **Celular → PC (microfone)**: o app manda o microfone por UDP; o PC toca
  essa voz no **CABLE Input** do VB-CABLE, e o Discord/jogo escolhe
  **CABLE Output** como microfone. Sem VB-CABLE, a voz sai na caixa de som
  do PC só para teste (dá eco — use fone no celular).

## Como rodar

1. Clonar o repositório e, uma vez só, restaurar o binário do Gradle:
   `py scripts/restaurar-binarios.py`
2. **PC**: VB-CABLE instalado, saída padrão do Windows = **CABLE Input**,
   rodar `pc/iniciar.bat`.
3. **Celular**: abrir a pasta `celular/` no Android Studio, rodar no
   aparelho (▶). O app acha o PC sozinho na Wi-Fi; tocar **Ouvir o PC**.
   Usar fone para não dar eco.

## Estado (2026-12-21)

- `pc/audio_pc.py`: testes no PC do Michel (2026-12-21 noite, Python
  3.14, pasta "Audio Eco", IP 192.168.0.177): PyAudioWPatch/PortAudio
  não enxergou **nenhuma** saída de áudio (`-9996` e lista vazia).
  Motor trocado para a biblioteca **SoundCard** (WASAPI direto via
  cffi, + numpy); programa lista as saídas, escolhe sozinho (evitando
  HDMI/monitor/Bluetooth) e aceita `--dispositivo "trecho do nome"`.
  Reteste com SoundCard (2026-12-21 noite): **também zero caixas** —
  duas bibliotecas diferentes, então o Windows dele não tem nenhuma
  saída de som ativa visível. `pc/diagnostico.bat` lista o que o
  Windows conhece (AudioEndpoint + Win32_SoundDevice). Diagnóstico
  dele (2026-12-21 noite): microfone Realtek OK, **Alto-falantes
  Realtek "Unknown"** (nada plugado na saída), drivers AMD/Realtek OK,
  sem saída padrão (`0x80070490`). Caminho: VB-CABLE vira a "caixa
  virtual" — instalar, reiniciar, saída padrão = CABLE Input, captura
  do loopback dele manda pro celular (ou plugar um fone P2 na saída
  verde, que também ativa o endpoint). O microfone de volta precisa
  de um segundo dispositivo virtual (senão mistura a voz no som
  capturado) — Voicemeeter Banana grátis ou VB-CABLE A+B; o programa
  já detecta cabo único e não toca o mic para não misturar.
  **Funcionou** (2026-12-21 noite): Michel instalou o VB-CABLE e a
  captura pegou ("barrinha mexendo"), ainda com a versão anterior do
  `audio_pc.py`. Metade do PC provada; falta o app do celular.
- `celular/`: app Android **Audio Eco** montado (Java puro, sem
  dependências; AGP 8.7.2/Gradle 8.11.1, mesmos do noBairru/app de
  remédio; uma tela, Ouvir o PC + Microfone, serviço em primeiro
  plano, descoberta por broadcast). Ainda **não compilado nem provado
  no POCO** — falta subir para um repositório privado e rodar no
  Android Studio dele.

## Como testar o PC

1. Instalar o Python (python.org, marcar "Add python.exe to PATH"), se ainda
   não tiver.
2. (Para virar microfone de verdade) Instalar o **VB-CABLE** do site oficial
   vb-audio.com/Cable: extrair o zip, rodar `VBCABLE_Setup_x64.exe` como
   administrador e reiniciar. Saída padrão depende do caso: com caixa/fone
   plugado, a padrão continua sendo a caixa/fone (o CABLE é só pro
   microfone); sem nenhuma saída física (caso do Michel em 2026-12-21), o
   **CABLE Input vira a saída padrão** e é ele que o programa captura.
3. Rodar `pc/iniciar.bat` (instala a biblioteca e abre o programa).
   Se o Windows perguntar do firewall, permitir em **rede privada**.
4. `py audio_pc.py --listar` mostra os dispositivos, se precisar conferir.

## Desenho do app do celular (Android, próximo passo)

Uma tela só, sem enfeite:

- Botão **Ouvir o PC** (liga/desliga)
- Botão **Microfone** (liga/desliga)
- Linha de estado: "Procurando o PC…" / "Conectado: NOME-DO-PC"

Por dentro:

- Ao abrir, manda `AUDIO_PC_HELLO` em broadcast UDP porta 50004 e espera o
  `AUDIO_PC_OK` do PC (assim não precisa digitar IP).
- **Ouvir**: recebe UDP 50005, toca com `AudioTrack` (PCM 16-bit, taxa e
  canais vêm no cabeçalho do pacote; fila curta, descarta pacote velho para
  o atraso não acumular).
- **Microfone**: `AudioRecord` mono 48 kHz, fonte `VOICE_COMMUNICATION`
  (cancelamento de eco do Android), manda UDP 50006 no mesmo formato.
- Permissão de microfone pedida só ao ligar o botão Microfone.
- Serviço em primeiro plano com notificação simples, para o Android/MIUI
  não matar o áudio com a tela bloqueada.

## Protocolo

Pacote UDP = cabeçalho de 16 bytes + PCM 16-bit little-endian.
Cabeçalho (big-endian): magic `AUPC` | seq u32 | taxa u32 | canais u8 |
reservado u8 | frames u16. Pacotes de ~10 ms (480 frames a 48 kHz).
Portas: 50004 descoberta, 50005 som do PC, 50006 microfone.

## Cuidados conhecidos

- **Eco**: som do PC saindo no alto-falante do celular volta pelo
  microfone. Fone no celular resolve; `VOICE_COMMUNICATION` ajuda.
- **Caixa do PC tocando junto**: o loopback ouve a saída padrão; baixar o
  volume da caixa pode baixar junto o que vai para o celular (testar no PC
  do Michel). Se incomodar, o passo seguinte é capturar de um cabo virtual
  separado.
- Só rede local: nada disso é exposto para a internet.

## Praticidade no PC (bandeja + abrir sozinho + .exe)

Na pasta `pc/`:

1. `gerar_exe.bat` — gera `dist/AudioEco.exe`, um arquivo só, sem depender
   de Python instalado.
2. `instalar_automatico.bat` — o Audio Eco passa a abrir sozinho quando o
   Windows liga, escondido na bandeja perto do relógio (ícone de ondas).
   Clique com o botão direito no ícone para ver o estado ou sair.
   Sem o `.exe` gerado, usa o Python escondido (`pythonw --bandeja`).
3. `remover_automatico.bat` — desfaz a abertura automática.

Manual, sem instalar nada: `py audio_pc.py --bandeja`.
