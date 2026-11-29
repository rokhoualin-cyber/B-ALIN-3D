package com.balin3d;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

public class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView playerView;
    private ProgressBar loading;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        playerView = new PlayerView(this);
        playerView.setUseController(true);
        playerView.setControllerAutoShow(true);
        root.addView(playerView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        loading = new ProgressBar(this);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                72, 72, android.view.Gravity.CENTER);
        root.addView(loading, progressParams);
        setContentView(root);

        String url = getIntent().getStringExtra("url");
        String title = getIntent().getStringExtra("title");
        setTitle(title == null ? "B-ALIN 3D" : title);

        if (url == null || url.trim().isEmpty()) {
            showPlaybackError("رابط البث فارغ. أعد إضافة playlist صحيحة.");
            return;
        }

        DefaultHttpDataSource.Factory httpFactory =
                new DefaultHttpDataSource.Factory()
                        .setUserAgent("Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 B-ALIN-3D")
                        .setConnectTimeoutMs(30000)
                        .setReadTimeoutMs(45000)
                        .setAllowCrossProtocolRedirects(true)
                        .setDefaultRequestProperties(java.util.Collections.singletonMap(
                                "Accept", "*/*"));

        DefaultMediaSourceFactory mediaSourceFactory =
                new DefaultMediaSourceFactory(this)
                        .setDataSourceFactory(httpFactory);

        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(mediaSourceFactory)
                .build();

        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build();
        player.setAudioAttributes(audioAttributes, true);
        player.setVolume(1.0f);
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                loading.setVisibility(playbackState == Player.STATE_BUFFERING
                        ? android.view.View.VISIBLE : android.view.View.GONE);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                loading.setVisibility(android.view.View.GONE);
                String detail = error.getErrorCodeName();
                String cause = error.getCause() == null ? "" :
                        "\nتفاصيل الاتصال: " + error.getCause().getClass().getSimpleName();
                showPlaybackError("تعذّر تشغيل هذه القناة.\n"
                        + "رمز الخطأ: " + detail + cause
                        + "\nتحقّق من الرابط أو صيغة البث أو صلاحية الاشتراك لدى المزوّد.");
            }
        });

        MediaItem.Builder mediaItem = new MediaItem.Builder()
                .setUri(Uri.parse(url.trim()));
        String lowerUrl = url.toLowerCase(java.util.Locale.ROOT);
        String path = Uri.parse(url.trim()).getPath();
        String lowerPath = path == null ? lowerUrl : path.toLowerCase(java.util.Locale.ROOT);
        if (lowerPath.endsWith(".m3u8") || lowerUrl.contains(".m3u8?")) {
            mediaItem.setMimeType(MimeTypes.APPLICATION_M3U8);
        } else if (lowerPath.endsWith(".mpd") || lowerUrl.contains(".mpd?")) {
            mediaItem.setMimeType(MimeTypes.APPLICATION_MPD);
        } else if (lowerPath.endsWith(".ism") || lowerPath.endsWith(".isml")
                || lowerUrl.contains("/manifest")) {
            mediaItem.setMimeType(MimeTypes.APPLICATION_SS);
        }
        player.setMediaItem(mediaItem.build());
        player.prepare();
        player.play();
    }


    @Override
    public void onBackPressed() {
        // Always return to the app's main screen instead of leaving the app.
        Intent home = new Intent(this, MainActivity.class);
        home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(home);
        finish();
    }

    private void showPlaybackError(String message) {
        new AlertDialog.Builder(this)
                .setTitle("B-ALIN 3D · Playback")
                .setMessage(message)
                .setPositiveButton("OK", (dialog, which) -> finish())
                .setCancelable(false)
                .show();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) {
            player.release();
            player = null;
        }
    }
}
