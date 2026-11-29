package com.balin3d;

import android.net.Uri;
import android.os.Bundle;
import android.app.Activity;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public class PlayerActivity extends Activity {
    private ExoPlayer player;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PlayerView view = new PlayerView(this);
        setContentView(view);
        String url = getIntent().getStringExtra("url");
        setTitle(getIntent().getStringExtra("title"));
        player = new ExoPlayer.Builder(this).build();
        view.setPlayer(player);
        if (url != null && !url.isEmpty()) {
            player.setMediaItem(MediaItem.fromUri(Uri.parse(url)));
            player.prepare();
            player.play();
        }
    }
    @Override protected void onStop() {
        super.onStop();
        if (player != null) { player.release(); player = null; }
    }
}
