package ir.bavileh.ronak;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Base64;

public class RonakService extends Service {
    public static final String ACTION_UPDATE = "ir.bavileh.ronak.UPDATE";
    public static final String ACTION_EVENT = "ir.bavileh.ronak.EVENT";
    private static final String CH = "ronak_playback";
    private static final int ID = 4411;
    private MediaSession session;
    private PowerManager.WakeLock wl;
    private String title = "", artist = "";
    private boolean playing = false;
    private Bitmap cover;
    private boolean showCover = true, btns = true, dismiss = false;
    private String lock = "full";
    private long pos = 0, dur = 0;
    private boolean fav = false;
    private AudioManager am;
    private AudioManager.OnAudioFocusChangeListener fl;
    private AudioFocusRequest fr;
    private boolean hasFocus = false, lostFocus = false;

    // Audio focus: pause when a call / another app takes the sound, resume when it is given back
    private void ensureFocus() {
        if (hasFocus) return;
        try {
            if (am == null) am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (fl == null) fl = new AudioManager.OnAudioFocusChangeListener() {
                @Override public void onAudioFocusChange(int c) {
                    if (c == AudioManager.AUDIOFOCUS_GAIN) { lostFocus = false; hasFocus = true; send("fgain"); }
                    else if (c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) { lostFocus = true; send("fpause"); }
                    else if (c == AudioManager.AUDIOFOCUS_LOSS) { lostFocus = false; hasFocus = false; send("floss"); dropFocus(); }
                }
            };
            int r;
            if (Build.VERSION.SDK_INT >= 26) {
                if (fr == null) fr = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setOnAudioFocusChangeListener(fl).build();
                r = am.requestAudioFocus(fr);
            } else {
                r = am.requestAudioFocus(fl, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            }
            hasFocus = (r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        } catch (Exception e) { }
    }

    private void dropFocus() {
        try {
            if (am == null || fl == null) return;
            if (Build.VERSION.SDK_INT >= 26) { if (fr != null) am.abandonAudioFocusRequest(fr); }
            else am.abandonAudioFocus(fl);
        } catch (Exception e) { }
        hasFocus = false;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "پخش موسیقی", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
        session = new MediaSession(this, "Ronak");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { send("play"); }
            @Override public void onPause() { send("pause"); }
            @Override public void onSkipToNext() { send("next"); }
            @Override public void onSkipToPrevious() { send("prev"); }
            @Override public void onSeekTo(long p) { sendPos("seek", p); }
            @Override public void onCustomAction(String action, Bundle extras) { if ("fav".equals(action)) send("fav"); else if ("close".equals(action)) send("close"); }
        });
        session.setActive(true);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ronak:play");
    }

    private void send(String a) {
        Intent i = new Intent(ACTION_EVENT);
        i.setPackage(getPackageName());
        i.putExtra("a", a);
        sendBroadcast(i);
    }

    private void sendPos(String a, long p) {
        Intent i = new Intent(ACTION_EVENT);
        i.setPackage(getPackageName());
        i.putExtra("a", a);
        i.putExtra("pos", p);
        sendBroadcast(i);
    }

    private PendingIntent act(String a, int req) {
        Intent i = new Intent(this, RonakService.class);
        i.setAction("ir.bavileh.ronak.CMD");
        i.putExtra("cmd", a);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getService(this, req, i, fl);
    }

    private Notification build() {
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent content = PendingIntent.getActivity(this, 0, open, fl);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        int small = getResources().getIdentifier("ic_stat_ronak", "drawable", getPackageName());
        if (small == 0) small = android.R.drawable.ic_media_play;
        b.setSmallIcon(small)
         .setContentTitle(title.isEmpty() ? "روناک" : title)
         .setContentText(artist)
         .setContentIntent(content)
         .setOngoing(playing)
         .setVisibility("hide".equals(lock) ? Notification.VISIBILITY_SECRET
             : "nocover".equals(lock) ? Notification.VISIBILITY_PRIVATE : Notification.VISIBILITY_PUBLIC);
        Notification.MediaStyle st = new Notification.MediaStyle().setMediaSession(session.getSessionToken());
        if (btns) {
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous, "قبلی", act("prev", 1)).build())
             .addAction(new Notification.Action.Builder(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, playing ? "توقف" : "پخش", act(playing ? "pause" : "play", 2)).build())
             .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next, "بعدی", act("next", 3)).build())
             .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "بستن", act("close", 4)).build());
            st.setShowActionsInCompactView(0, 1, 2);
        }
        b.setStyle(st);
        if (cover != null && showCover) b.setLargeIcon(cover);
        if ("nocover".equals(lock)) {
            Notification.Builder pb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
            pb.setSmallIcon(small)
              .setContentTitle(title.isEmpty() ? "روناک" : title)
              .setContentText(artist);
            b.setPublicVersion(pb.build());
        }
        return b.build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            if ("ir.bavileh.ronak.CMD".equals(intent.getAction())) {
                String c = intent.getStringExtra("cmd");
                if (c != null) send(c);
                return START_NOT_STICKY;
            }
            if (ACTION_UPDATE.equals(intent.getAction())) {
                title = intent.getStringExtra("title");
                artist = intent.getStringExtra("artist");
                playing = intent.getBooleanExtra("playing", false);
                showCover = intent.getBooleanExtra("showCover", true);
                btns = intent.getBooleanExtra("btns", true);
                dismiss = intent.getBooleanExtra("dismiss", false);
                pos = intent.getLongExtra("pos", 0);
                dur = intent.getLongExtra("dur", 0);
                fav = intent.getBooleanExtra("fav", false);
                if (playing) ensureFocus();
                else if (!lostFocus && hasFocus) dropFocus();
                String lk = intent.getStringExtra("lock");
                lock = lk == null ? "full" : lk;
                String cv = intent.getStringExtra("cover");
                cover = null;
                if (cv != null && cv.length() > 20) {
                    try {
                        int k = cv.indexOf(',');
                        byte[] d = Base64.decode(k >= 0 ? cv.substring(k + 1) : cv, Base64.DEFAULT);
                        cover = BitmapFactory.decodeByteArray(d, 0, d.length);
                    } catch (Exception e) {}
                }
                try {
                    MediaMetadata.Builder mb = new MediaMetadata.Builder();
                    if (!"hide".equals(lock)) {
                        mb.putString(MediaMetadata.METADATA_KEY_TITLE, title);
                        mb.putString(MediaMetadata.METADATA_KEY_ARTIST, artist);
                        // cover goes only to the notification (small thumbnail); art in the session makes the system card draw it huge
                        if (dur > 0) mb.putLong(MediaMetadata.METADATA_KEY_DURATION, dur);
                    } else {
                        mb.putString(MediaMetadata.METADATA_KEY_TITLE, "روناک");
                    }
                    session.setMetadata(mb.build());
                } catch (Exception e) {}
                PlaybackState.Builder pbs = new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
                    .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, 1f);
                if (!"hide".equals(lock)) {
                    int hOn = getResources().getIdentifier("ic_heart_on", "drawable", getPackageName());
                    int hOff = getResources().getIdentifier("ic_heart_off", "drawable", getPackageName());
                    int xIc = getResources().getIdentifier("ic_close_x", "drawable", getPackageName());
                    pbs.addCustomAction(new PlaybackState.CustomAction.Builder("fav", fav ? "حذف از علاقه‌مندی" : "علاقه‌مندی",
                        fav ? (hOn != 0 ? hOn : android.R.drawable.btn_star_big_on) : (hOff != 0 ? hOff : android.R.drawable.btn_star_big_off)).build());
                    pbs.addCustomAction(new PlaybackState.CustomAction.Builder("close", "بستن",
                        xIc != 0 ? xIc : android.R.drawable.ic_menu_close_clear_cancel).build());
                }
                session.setPlaybackState(pbs.build());
                if (playing && !wl.isHeld()) wl.acquire();
                if (!playing && wl.isHeld()) wl.release();
                Notification n = build();
                if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                else startForeground(ID, n);
                if (!playing) {
                    if (dismiss) {
                        stopForeground(true);
                        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(ID);
                        return START_NOT_STICKY;
                    }
                    stopForeground(false);
                }
                ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(ID, n);
            }
        }
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onDestroy() {
        try { if (wl != null && wl.isHeld()) wl.release(); } catch (Exception e) {}
        try { session.release(); } catch (Exception e) {}
        dropFocus();
        super.onDestroy();
    }
}
