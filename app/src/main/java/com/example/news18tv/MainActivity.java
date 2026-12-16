package com.example.news18tv;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.widget.Button;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The single screen. One big button; OK on the remote presses it.
 *
 * Every press runs a brand-new live verification and opens YouTube only if that verification
 * returned LIVE. No video id is stored anywhere.
 */
public class MainActivity extends Activity {

    /** While this screen is in front, refresh the status indicator every 5 minutes. */
    private static final long RECHECK_INTERVAL_MS = 5 * 60 * 1000L;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable periodicRecheck = new Runnable() {
        @Override
        public void run() {
            startCheck(false);
        }
    };

    private LiveVerifier verifier; // null when the build has no API key
    private int generation = 0;    // results of superseded checks are discarded

    private View dot;
    private TextView liveLabel;
    private TextView headline;
    private TextView detail;
    private Button watch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dot = findViewById(R.id.live_dot);
        liveLabel = findViewById(R.id.live_label);
        headline = findViewById(R.id.headline);
        detail = findViewById(R.id.detail);
        watch = findViewById(R.id.watch_button);

        String key = BuildConfig.YT_API_KEY;
        if (!key.isEmpty()) {
            verifier = new LiveVerifier(
                    new YouTubeHttpTransport(key, getPackageName(), AppSigning.sha1Hex(this)),
                    BuildConfig.CHANNEL_HANDLE,
                    BuildConfig.EXPECTED_CHANNEL_ID,
                    BuildConfig.STRICT_DURATION);
        }

        watch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startCheck(true);
            }
        });
        watch.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.animate().scaleX(hasFocus ? 1.05f : 1f).scaleY(hasFocus ? 1.05f : 1f).setDuration(150).start();
            }
        });
        watch.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        startCheck(false); // fresh status whenever the app opens or we return from YouTube
    }

    @Override
    protected void onPause() {
        super.onPause();
        generation++; // drop any in-flight result
        main.removeCallbacks(periodicRecheck);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    /**
     * @param launchIfLive true when the user pressed the button: open YouTube if (and only if) this
     *                     fresh verification says LIVE.
     */
    private void startCheck(final boolean launchIfLive) {
        final int myGeneration = ++generation;
        main.removeCallbacks(periodicRecheck);
        render(UiModel.checking());

        io.execute(new Runnable() {
            @Override
            public void run() {
                final LiveCheckResult result = verifier == null
                        ? LiveCheckResult.notConfigured()
                        : verifier.verify();
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        onResult(myGeneration, result, launchIfLive);
                    }
                });
            }
        });
    }

    private void onResult(int myGeneration, LiveCheckResult result, boolean launchIfLive) {
        if (myGeneration != generation || isFinishing()) {
            return; // superseded by a newer check, or the screen is gone
        }
        render(UiModel.from(result));
        main.postDelayed(periodicRecheck, RECHECK_INTERVAL_MS);

        if (launchIfLive && result.isLive()) {
            if (YouTubeLauncher.open(this, result.videoId) == YouTubeLauncher.Outcome.YOUTUBE_MISSING) {
                render(UiModel.youtubeMissing());
            }
        }
    }

    private void render(UiModel m) {
        liveLabel.setText(m.label);
        headline.setText(m.headline);
        headline.setVisibility(m.headline.isEmpty() ? View.GONE : View.VISIBLE);
        detail.setText(m.detail);

        int color;
        switch (m.indicator) {
            case LIVE:
                color = getResources().getColor(R.color.live_red);
                break;
            case CHECKING:
                color = getResources().getColor(R.color.checking_amber);
                break;
            default:
                color = getResources().getColor(R.color.off_grey);
                break;
        }
        ((GradientDrawable) dot.getBackground().mutate()).setColor(color);
        liveLabel.setTextColor(color);

        dot.clearAnimation();
        if (m.indicator == UiModel.Indicator.LIVE) {
            AlphaAnimation blink = new AlphaAnimation(1f, 0.25f);
            blink.setDuration(800);
            blink.setRepeatMode(Animation.REVERSE);
            blink.setRepeatCount(Animation.INFINITE);
            dot.startAnimation(blink);
        }
    }
}
