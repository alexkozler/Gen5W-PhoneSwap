package com.gen5w.phoneswap;

import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.dipo.DiPOManager;
import android.os.Handler;
import android.os.IBinder;
import android.phoneprojection.PPManager;
import android.util.Log;

import com.broadcom.bt.hfdevice.hfbtcm.HfDeviceBTCMManager;
import com.hkmc.gpm.GpmManager;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A car for the emulator: the state behind the stand-ins for the car's classes in this folder, so that the app's real
 * code runs against it. The state comes from the system property debug.car when the process starts, and then from
 *   am broadcast -a com.gen5w.phoneswap.CAR --es set "aa=2;event=gpm"
 * Phones are named 1 to 6. Keys: see {@link #set}.
 */
public final class FakeCar extends Application {
    private static final String TAG = "FakeCar";
    private static final String[] NAMES = {
            "iPhone 16", "Pixel 9 Pro", "Galaxy S25", "Very Long Phone Name for Testing", "iPhone 15", "Pixel 8"};
    private static final int[] TYPES = {1, 2, 2, 1, 1, 0};

    public static final Handler MAIN = new Handler();
    public static final Map<String, String> STATE = new LinkedHashMap<>();
    public static volatile int reads;
    private static Context app;

    static {
        set("bt=1;ready=1;bind=5;phones=3;connected=1,2;ready_phones=;aa=2;cp=0;dipo=0;connecting=0;calling=0;profile=1;"
                + "features=1;slow=0;broken=0;switch=300");
    }

    /**
     * bt, ready: Bluetooth on, its manager ready. bind: ms until it is bound, -1 for never. phones: how many are paired.
     * connected: those on Bluetooth. aa, cp, connecting: the phone on which projection runs or starts, 0 for none.
     * calling: Bluetooth tries to reach some phone. dipo: CarPlay's status, which the car changes only after its event.
     * slow: ms a read takes. broken: reads fail. switch: ms a switch takes. event: what the car then reports (bt, gpm,
     * start and close for CarPlay, profile, bound, unbound).
     */
    static void set(String text) {
        for (String item : text.split(";")) {
            int at = item.indexOf('=');
            if (at < 0) continue;
            String key = item.substring(0, at), value = item.substring(at + 1);
            if (key.equals("event")) event(value);
            else synchronized (STATE) { STATE.put(key, value); }
        }
    }

    public static String get(String key) { synchronized (STATE) { return STATE.get(key); } }

    public static int number(String key) { return Integer.parseInt(get(key)); }

    public static boolean on(String key) { return !"0".equals(get(key)); }

    private static void event(String name) {
        Log.i(TAG, "event " + name);
        if (name.equals("bt")) HfDeviceBTCMManager.fire();
        else if (name.equals("gpm")) GpmManager.fire();
        else if (name.equals("bound")) HfDeviceBTCMManager.bind(true);
        else if (name.equals("unbound")) HfDeviceBTCMManager.bind(false);
        else if (name.equals("start") || name.equals("close")) app.sendBroadcast(new Intent("com.daudio.app.dipo." + name));
        else if (name.equals("profile")) app.sendBroadcast(new Intent("com.mobis.intent.USER_TYPE_NOTIFICATION"));
    }

    public static String address(int phone) { return phone == 0 ? "" : "00:00:00:00:00:0" + phone; }

    public static int phone(String address) { return address.charAt(address.length() - 1) - '0'; }

    public static int type(int phone) { return TYPES[phone - 1]; }

    public static String name(int phone) { return NAMES[phone - 1]; }

    public static BluetoothDevice device(int phone) {
        return phone == 0 ? null : BluetoothAdapter.getDefaultAdapter().getRemoteDevice(address(phone));
    }

    /** What the car's projection service does with a request: the other phone goes, this one comes. */
    public static void connect(String address) {
        int phone = phone(address);
        Log.i(TAG, "REQUEST connect " + name(phone));
        set((on("cp") ? "event=close" : "aa=0;event=gpm") + ";connecting=" + phone + ";event=bt");
        MAIN.postDelayed(() -> set("dipo=0;connecting=0;"
                + (type(phone) == 1 ? "cp=" + phone + ";event=start" : "cp=0;aa=" + phone + ";event=gpm")), number("switch"));
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        app = this;
        try {
            set((String) Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, "debug.car"));
            installBluetooth();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (intent.hasExtra("set")) set(intent.getStringExtra("set"));
                Log.i(TAG, "reads=" + reads);
            }
        }, new IntentFilter("com.gen5w.phoneswap.CAR"));
    }

    @Override public Object getSystemService(String name) {
        if (name.equals("phoneprojection")) return on("features") ? new PPManager() : null;
        return name.equals("dipo") ? new DiPOManager() : super.getSystemService(name);
    }

    /** The emulator has no Bluetooth: its service answers from here, in this process only. */
    @SuppressWarnings("unchecked")
    private static void installBluetooth() throws Exception {
        Object bluetooth = fake("android.bluetooth.IBluetooth", (proxy, method, args) -> {
            String name = method.getName();
            if (name.equals("isEnabled")) return on("bt");
            if (name.equals("getRemoteName")) return name(phone(((BluetoothDevice) args[0]).getAddress()));
            return nothing(method.getReturnType());
        });
        Object manager = fake("android.bluetooth.IBluetoothManager", (proxy, method, args) ->
                method.getName().equals("registerAdapter") ? bluetooth : nothing(method.getReturnType()));
        Object binder = fake("android.os.IBinder", (proxy, method, args) ->
                method.getName().equals("queryLocalInterface") ? manager : nothing(method.getReturnType()));
        Field cache = Class.forName("android.os.ServiceManager").getDeclaredField("sCache");
        cache.setAccessible(true);
        ((HashMap<String, IBinder>) cache.get(null)).put("bluetooth_manager", (IBinder) binder);
    }

    private static Object fake(String type, InvocationHandler answers) throws Exception {
        return Proxy.newProxyInstance(FakeCar.class.getClassLoader(), new Class<?>[]{Class.forName(type)}, answers);
    }

    private static Object nothing(Class<?> type) {
        return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : null;
    }
}
