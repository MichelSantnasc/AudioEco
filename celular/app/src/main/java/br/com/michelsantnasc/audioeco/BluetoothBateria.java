package br.com.michelsantnasc.audioeco;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.lang.reflect.Method;
import java.util.Set;

/** Le a bateria do aparelho Bluetooth conectado (fone etc.), se ele informar. */
final class BluetoothBateria {

    private BluetoothBateria() {}

    /** Texto tipo "🎧 Fone X · 80%", ou null se nada conectado/sem bateria. */
    static String texto(Context contexto) {
        try {
            if (Build.VERSION.SDK_INT >= 31
                    && contexto.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                            != PackageManager.PERMISSION_GRANTED) {
                return "🎧 abra o app e permita o Bluetooth";
            }
            BluetoothAdapter adaptador = BluetoothAdapter.getDefaultAdapter();
            if (adaptador == null || !adaptador.isEnabled()) return null;
            Set<BluetoothDevice> pareados = adaptador.getBondedDevices();
            if (pareados == null) return null;
            for (BluetoothDevice aparelho : pareados) {
                if (!conectado(aparelho)) continue;
                int bateria = bateria(aparelho);
                String nome = aparelho.getName();
                if (nome == null) nome = "Bluetooth";
                if (bateria >= 0 && bateria <= 100) {
                    return "🎧 " + nome + " · " + bateria + "%";
                }
                return "🎧 " + nome;
            }
        } catch (Exception ignorado) {
            // Sem permissao ou aparelho nao informa: widget fica sem a linha.
        }
        return null;
    }

    private static boolean conectado(BluetoothDevice aparelho) {
        try {
            Method metodo = aparelho.getClass().getMethod("isConnected");
            Object r = metodo.invoke(aparelho);
            return r instanceof Boolean && (Boolean) r;
        } catch (Exception e) {
            return false;
        }
    }

    private static int bateria(BluetoothDevice aparelho) {
        try {
            Method metodo = aparelho.getClass().getMethod("getBatteryLevel");
            Object r = metodo.invoke(aparelho);
            return r instanceof Integer ? (Integer) r : -1;
        } catch (Exception e) {
            return -1;
        }
    }
}
