package app.crate.player;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.IBinder;

public class PlayerService extends Service {
  private MediaSession session;
  private Bitmap cover;
  private String coverUrl = "";
  private Intent last;

  @Override public void onCreate() {
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("play", "Playback", NotificationManager.IMPORTANCE_LOW));
    session = new MediaSession(this, "Crate");
    session.setCallback(new MediaSession.Callback() {
      @Override public void onPlay() { MainActivity.send("play"); }
      @Override public void onPause() { MainActivity.send("pause"); }
      @Override public void onSkipToNext() { MainActivity.send("next"); }
      @Override public void onSkipToPrevious() { MainActivity.send("prev"); }
      @Override public void onCustomAction(String a, android.os.Bundle e) { MainActivity.send(a); }
    });
    session.setActive(true);
  }

  @Override public int onStartCommand(Intent i, int flags, int id) {
    if (i == null) return START_NOT_STICKY;
    String action = i.getAction();
    if (action != null) { MainActivity.send(action); return START_NOT_STICKY; }
    last = i;
    show();
    String url = i.getStringExtra("art");
    if (!url.equals(coverUrl)) {
      coverUrl = url;
      cover = null;
      if (!url.isEmpty()) new Thread(() -> {
        try (java.io.InputStream in = new java.net.URL(url).openStream()) {
          Bitmap b = BitmapFactory.decodeStream(in);
          getMainExecutor().execute(() -> { if (url.equals(coverUrl)) { cover = b; show(); } });
        } catch (java.io.IOException ignored) { }
      }).start();
    }
    return START_NOT_STICKY;
  }

  private Notification.Action button(int icon, String name, String cmd) {
    PendingIntent p = PendingIntent.getService(this, cmd.hashCode(), new Intent(this, PlayerService.class).setAction(cmd), PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Action.Builder(Icon.createWithResource(this, icon), name, p).build();
  }

  private void show() {
    boolean on = last.getBooleanExtra("on", false);
    String title = last.getStringExtra("t"), artist = last.getStringExtra("a");
    session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title)
        .putString(MediaMetadata.METADATA_KEY_ARTIST, artist).putLong(MediaMetadata.METADATA_KEY_DURATION, last.getIntExtra("dur", 0))
        .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover).build());
    session.setPlaybackState(new PlaybackState.Builder()
        .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
        .addCustomAction("back", "Back 5 seconds", android.R.drawable.ic_media_rew)
        .addCustomAction("fwd", "Forward 5 seconds", android.R.drawable.ic_media_ff)
        .setState(on ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, last.getIntExtra("pos", 0), on ? 1f : 0f).build());
    PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
    startForeground(1, new Notification.Builder(this, "play").setSmallIcon(R.drawable.ic_note).setContentTitle(title).setContentText(artist)
        .setLargeIcon(cover).setContentIntent(open).setVisibility(Notification.VISIBILITY_PUBLIC)
        .addAction(button(android.R.drawable.ic_media_previous, "Previous", "prev"))
        .addAction(button(android.R.drawable.ic_media_rew, "Back 5 seconds", "back"))
        .addAction(button(on ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, "Play or pause", on ? "pause" : "play"))
        .addAction(button(android.R.drawable.ic_media_ff, "Forward 5 seconds", "fwd"))
        .addAction(button(android.R.drawable.ic_media_next, "Next", "next"))
        .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 2, 4))
        .build());
  }

  @Override public void onDestroy() { session.release(); }
  @Override public IBinder onBind(Intent i) { return null; }
}
