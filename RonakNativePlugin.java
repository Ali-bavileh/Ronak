package ir.bavileh.ronak;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ContentUris;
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
                notifyListeners("action", o, true);
            }
        };
        IntentFilter f = new IntentFilter(RonakService.ACTION_EVENT);
        ContextCompat.registerReceiver(getContext(), receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED);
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
        try { getContext().unregisterReceiver(receiver); } catch (Exception e) {}
        getContext().stopService(new Intent(getContext(), RonakService.class));
    }
}
