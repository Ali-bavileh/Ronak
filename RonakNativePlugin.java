package ir.bavileh.ronak;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ContentUris;
import androidx.annotation.RequiresApi;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Size;
import androidx.core.content.ContextCompat;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@CapacitorPlugin(
    name = "RonakNative",
    permissions = {
        @Permission(strings = {"android.permission.READ_MEDIA_AUDIO"}, alias = "audio"),
        @Permission(strings = {"android.permission.READ_EXTERNAL_STORAGE"}, alias = "storage")
    }
)
public class RonakNativePlugin extends Plugin {
    private BroadcastReceiver receiver;
    private BroadcastReceiver noisyReceiver;
    private AudioDeviceCallback devCb;
    private final ExecutorService pool = Executors.newFixedThreadPool(3);

    @Override
    public void load() {
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                String a = i.getStringExtra("a");
                if (a == null) return;
                JSObject o = new JSObject();
                o.put("a", a);
                long ps = i.getLongExtra("pos", -1);
                if (ps >= 0) o.put("pos", ps);
                notifyListeners("action", o, true);
            }
        };
        IntentFilter f = new IntentFilter(RonakService.ACTION_EVENT);
        ContextCompat.registerReceiver(getContext(), receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED);

        // headphones unplugged / bluetooth dropped -> JS decides whether to pause
        noisyReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                JSObject o = new JSObject();
                o.put("a", "noisy");
                notifyListeners("dev", o, false);
            }
        };
        ContextCompat.registerReceiver(getContext(), noisyReceiver,
            new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_EXPORTED);

        if (Build.VERSION.SDK_INT >= 23) regDevCb();
    }

    @RequiresApi(23)
    private void regDevCb() {
        // external output connected / disconnected
        try {
            AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            devCb = new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] list) {
                    for (AudioDeviceInfo d : list) {
                        if (d.isSink() && isExternal(d.getType())) {
                            JSObject o = new JSObject();
                            o.put("a", "added");
                            o.put("n", d.getProductName() == null ? "" : d.getProductName().toString());
                            notifyListeners("dev", o, false);
                            break;
                        }
                    }
                }
            };
            am.registerAudioDeviceCallback(devCb, new Handler(Looper.getMainLooper()));
        } catch (Exception e) {}
    }

    private static boolean isExternal(int t) {
        return t == 3 || t == 4 || t == 7 || t == 8 || t == 11 || t == 22 || t == 26 || t == 27;
    }

    private static String typeName(int t) {
        switch (t) {
            case 2: return "اسپیکر گوشی";
            case 3: case 4: return "هدفون سیمی";
            case 7: case 8: case 26: case 27: return "بلوتوث";
            case 11: case 22: return "USB";
            case 9: return "HDMI";
            default: return null;
        }
    }

    @PluginMethod
    public void devices(PluginCall call) {
        JSArray arr = new JSArray();
        if (Build.VERSION.SDK_INT >= 23) try {
            AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                String tn = typeName(d.getType());
                if (tn == null) continue;
                JSObject o = new JSObject();
                o.put("n", d.getProductName() == null ? "" : d.getProductName().toString());
                o.put("t", tn);
                arr.put(o);
            }
        } catch (Exception e) {}
        JSObject ret = new JSObject();
        ret.put("list", arr);
        call.resolve(ret);
    }

    @PluginMethod
    public void openSys(PluginCall call) {
        String what = call.getString("what", "");
        Context c = getContext();
        try {
            Intent i = null;
            if ("battery".equals(what)) {
                i = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            } else if ("app".equals(what)) {
                i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName()));
            } else if ("output".equals(what)) {
                try {
                    Intent p = new Intent("com.android.settings.panel.action.MEDIA_OUTPUT");
                    p.putExtra("com.android.settings.panel.extra.PACKAGE_NAME", c.getPackageName());
                    p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(p);
                    call.resolve();
                    return;
                } catch (Exception e1) {
                    try {
                        if (Build.VERSION.SDK_INT < 29) throw new Exception("old");
                        Intent p = new Intent("android.settings.panel.action.VOLUME");
                        p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        c.startActivity(p);
                        call.resolve();
                        return;
                    } catch (Exception e2) {
                        i = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
                    }
                }
            }
            if (i == null) { call.reject("what"); return; }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            call.resolve();
        } catch (Exception e) {
            call.reject(String.valueOf(e.getMessage()));
        }
    }

    @PluginMethod
    public void batteryOk(PluginCall call) {
        JSObject ret = new JSObject();
        boolean ok = false;
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                ok = pm.isIgnoringBatteryOptimizations(getContext().getPackageName());
            } else ok = true;
        } catch (Exception e) {}
        ret.put("ok", ok);
        call.resolve(ret);
    }

    @PluginMethod
    public void requestPerms(PluginCall call) {
        if (Build.VERSION.SDK_INT >= 33) {
            getActivity().requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7001);
        }
        call.resolve();
    }

    @PluginMethod
    public void update(PluginCall call) {
        Intent i = new Intent(getContext(), RonakService.class);
        i.setAction(RonakService.ACTION_UPDATE);
        i.putExtra("title", call.getString("title", ""));
        i.putExtra("artist", call.getString("artist", ""));
        i.putExtra("playing", call.getBoolean("playing", false));
        i.putExtra("cover", call.getString("cover", ""));
        i.putExtra("showCover", call.getBoolean("showCover", true));
        i.putExtra("btns", call.getBoolean("btns", true));
        i.putExtra("dismiss", call.getBoolean("dismiss", false));
        i.putExtra("lock", call.getString("lock", "full"));
        i.putExtra("pos", (long) (call.getDouble("pos", 0.0).doubleValue()));
        i.putExtra("dur", (long) (call.getDouble("dur", 0.0).doubleValue()));
        i.putExtra("fav", call.getBoolean("fav", false));
        try {
            if (Build.VERSION.SDK_INT >= 26) getContext().startForegroundService(i);
            else getContext().startService(i);
            call.resolve();
        } catch (Exception e) {
            call.reject(String.valueOf(e.getMessage()));
        }
    }

    private String audioAlias() {
        return Build.VERSION.SDK_INT >= 33 ? "audio" : "storage";
    }

    @PluginMethod
    public void scan(PluginCall call) {
        if (getPermissionState(audioAlias()) != PermissionState.GRANTED) {
            requestPermissionForAlias(audioAlias(), call, "permDone");
            return;
        }
        doScan(call);
    }

    @PermissionCallback
    private void permDone(PluginCall call) {
        if (getPermissionState(audioAlias()) == PermissionState.GRANTED) doScan(call);
        else call.reject("denied");
    }

    private void doScan(final PluginCall call) {
        pool.execute(new Runnable() {
            @Override
            public void run() {
                Cursor c = null;
                try {
                    Uri base = Build.VERSION.SDK_INT >= 29
                        ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                        : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                    String[] proj = {
                        MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.DISPLAY_NAME,
                        MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.ARTIST,
                        MediaStore.Audio.Media.ALBUM,
                        MediaStore.Audio.Media.ALBUM_ID,
                        MediaStore.Audio.Media.DURATION,
                        MediaStore.Audio.Media.SIZE,
                        MediaStore.Audio.Media.DATA
                    };
                    String sel = MediaStore.Audio.Media.IS_ALARM + "=0 AND "
                        + MediaStore.Audio.Media.IS_NOTIFICATION + "=0 AND "
                        + MediaStore.Audio.Media.IS_RINGTONE + "=0";
                    c = getContext().getContentResolver().query(base, proj, sel, null,
                        MediaStore.Audio.Media.DISPLAY_NAME + " COLLATE NOCASE ASC");
                    JSArray arr = new JSArray();
                    if (c != null) {
                        while (c.moveToNext()) {
                            String path = c.getString(8);
                            if (path == null || path.length() == 0) continue;
                            JSObject o = new JSObject();
                            o.put("id", String.valueOf(c.getLong(0)));
                            o.put("name", c.getString(1) == null ? "" : c.getString(1));
                            o.put("title", c.getString(2) == null ? "" : c.getString(2));
                            o.put("artist", c.getString(3) == null ? "" : c.getString(3));
                            o.put("album", c.getString(4) == null ? "" : c.getString(4));
                            o.put("aid", String.valueOf(c.getLong(5)));
                            o.put("dur", c.getLong(6));
                            o.put("size", c.getLong(7));
                            o.put("path", path);
                            arr.put(o);
                        }
                    }
                    JSObject ret = new JSObject();
                    ret.put("songs", arr);
                    call.resolve(ret);
                } catch (Exception e) {
                    call.reject(String.valueOf(e.getMessage()));
                } finally {
                    if (c != null) c.close();
                }
            }
        });
    }

    @PluginMethod
    public void thumb(final PluginCall call) {
        final String id = call.getString("id", "");
        final int sz = call.getInt("size", 160);
        pool.execute(new Runnable() {
            @Override
            public void run() {
                JSObject ret = new JSObject();
                ret.put("b", "");
                try {
                    if (Build.VERSION.SDK_INT >= 29 && id.length() > 0) {
                        Uri u = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, Long.parseLong(id));
                        Bitmap bm = getContext().getContentResolver().loadThumbnail(u, new Size(sz, sz), null);
                        if (bm != null) {
                            ByteArrayOutputStream bo = new ByteArrayOutputStream();
                            bm.compress(Bitmap.CompressFormat.JPEG, 82, bo);
                            ret.put("b", Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP));
                        }
                    }
                } catch (Exception e) {
                    // no embedded art for this file
                }
                call.resolve(ret);
            }
        });
    }

    @PluginMethod
    public void stop(PluginCall call) {
        getContext().stopService(new Intent(getContext(), RonakService.class));
        call.resolve();
    }

    @Override
    protected void handleOnDestroy() {
        try { pool.shutdownNow(); } catch (Exception e) {}
        try { getContext().unregisterReceiver(noisyReceiver); } catch (Exception e) {}
        try { ((AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE)).unregisterAudioDeviceCallback(devCb); } catch (Exception e) {}
        try { getContext().unregisterReceiver(receiver); } catch (Exception e) {}
        getContext().stopService(new Intent(getContext(), RonakService.class));
    }
}
