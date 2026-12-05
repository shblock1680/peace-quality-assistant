package com.pubgquality.assistant;

import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.widget.MediaController;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** 播放内置的 Shizuku 激活教程视频（来自 assets）。 */
public class TutorialActivity extends AppCompatActivity {

    private static final String ASSET = "shizuku_tutorial.mp4";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tutorial);
        StyleKit.apply(this);

        findViewById(R.id.btnCloseTutorial).setOnClickListener(v -> finish());

        VideoView video = findViewById(R.id.video);
        File cached = new File(getCacheDir(), ASSET);
        if (!cached.exists()) {
            try (InputStream in = getAssets().open(ASSET);
                 FileOutputStream out = new FileOutputStream(cached)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            } catch (Throwable ignored) {
            }
        }
        if (cached.exists()) {
            MediaController controller = new MediaController(this);
            controller.setAnchorView(video);
            video.setMediaController(controller);
            video.setVideoURI(Uri.fromFile(cached));
            video.setOnPreparedListener(MediaPlayer::start);
        }
    }
}
