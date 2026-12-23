package io.github.andy312432.autocanvas;

import android.media.*;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.*;
import android.os.*;
import android.service.media.MediaBrowserService;
import android.speech.tts.*;
import java.util.*;

public class Voice extends MediaBrowserService {
  MediaSession session;
  TextToSpeech tts;
  boolean ready, active, pending;
  Handler h = new Handler(Looper.getMainLooper());
  long serial = -1;
  String title = "AutoCanvas", detail;

  void refresh() {
    detail = Reader.current(true) == null ? Reader.status : "投影中";
    String uri = Reader.current(true) == null || Art.uri == null ? null : Art.uri.toString();
    session.setMetadata(
        new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, uri)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI, uri)
            .putString(MediaMetadata.METADATA_KEY_ART_URI, uri)
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, detail)
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "read")
            .build());
  }

  Runnable tick =
      new Runnable() {
        public void run() {
          if (!Reader.connected) {
            refresh();
            stop();
            return;
          }
          if (serial != Reader.serial) {
            serial = Reader.serial;
            refresh();
            notifyChildrenChanged("root");
          }
          h.postDelayed(this, 1000);
        }
      };

  void stop() {
    active = false;
    session.setActive(false);
    h.removeCallbacks(tick);
    state(false);
  }

  void state(boolean playing) {
    session.setPlaybackState(
        new PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY
                    | PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
                    | PlaybackState.ACTION_PAUSE
                    | PlaybackState.ACTION_STOP
                    | PlaybackState.ACTION_PLAY_PAUSE)
            .setState(
                playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                0,
                playing ? 1 : 0)
            .build());
  }

  void play() {
    if (!ready) {
      pending = true;
      return;
    }
    if (!active) {
      active = true;
      session.setActive(true);
      h.removeCallbacks(tick);
      h.postDelayed(tick, 1500);
    }
    refresh();
    state(true);
    if (tts.speak(
            Reader.current(false) == null ? Reader.status : "已連接虛擬螢幕",
            TextToSpeech.QUEUE_FLUSH,
            null,
            "report")
        == TextToSpeech.ERROR) state(false);
  }

  public void onCreate() {
    super.onCreate();
    session = new MediaSession(this, "AutoCanvas");
    setSessionToken(session.getSessionToken());
    session.setCallback(
        new MediaSession.Callback() {
          public void onPlay() {
            play();
          }

          public void onPlayFromMediaId(String id, Bundle b) {
            if ("read".equals(id)) play();
          }

          public void onPause() {
            pending = false;
            tts.stop();
            state(false);
          }

          public void onStop() {
            onPause();
            stop();
          }
        });
    state(false);
    refresh();
    tts =
        new TextToSpeech(
            this,
            s -> {
              if (s == TextToSpeech.SUCCESS) {
                ready = tts.setLanguage(Locale.TAIWAN) >= 0;
                if (pending) {
                  pending = false;
                  play();
                }
              }
            });
    tts.setOnUtteranceProgressListener(
        new UtteranceProgressListener() {
          public void onStart(String id) {}

          public void onDone(String id) {
            h.post(() -> state(false));
          }

          public void onError(String id) {
            onDone(id);
          }
        });
  }

  public BrowserRoot onGetRoot(String p, int uid, Bundle b) {
    return ("com.google.android.projection.gearhead".equals(p)
            || "com.google.android.gms".equals(p)
            || getPackageName().equals(p)
            || uid == 1000)
        ? new BrowserRoot("root", null)
        : null;
  }

  public void onLoadChildren(String parent, Result<List<MediaItem>> r) {
    if (!h.hasCallbacks(tick)) h.postDelayed(tick, 1500);
    refresh();
    r.sendResult(
        Collections.singletonList(
            new MediaItem(
                new MediaDescription.Builder()
                    .setMediaId("read")
                    .setIconUri(Art.uri)
                    .setTitle(title)
                    .setSubtitle(detail + "・播報連線狀態")
                    .build(),
                MediaItem.FLAG_PLAYABLE)));
  }

  public void onDestroy() {
    h.removeCallbacksAndMessages(null);
    tts.shutdown();
    session.release();
    super.onDestroy();
  }
}
