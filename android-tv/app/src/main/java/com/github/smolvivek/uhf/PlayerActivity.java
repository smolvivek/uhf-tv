package com.github.smolvivek.uhf;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Full screen, like a television: the section keeps playing while channel up/down moves through
 * it, the on-screen display fades in on every change, and a finished video moves on by itself.
 */
public class PlayerActivity extends Activity {

    private static final long OSD_MILLIS = 4000;
    private static final long TICK_MS = 500;

    private Library.Session session;
    private FrameLayout stage;
    private FrameLayout osd;
    private TextView osdTopLeft;
    private TextView osdTopRight;
    private TextView osdTitle;
    private TextView osdMeta;
    private TextView elapsed;
    private TextView total;
    private TextView pausedBadge;
    private LinearLayout progressRow;
    private Bar bar;
    private TextView message;

    // The channel sidebar that opens over the picture on LEFT, so the section can change
    // without stopping what is playing.
    private FrameLayout sidebarOverlay;
    private LinearLayout overlaySections;
    private LinearLayout overlayTagBox;
    private final List<OverlayNavRow> overlayNavRows = new java.util.ArrayList<>();
    private final List<OverlayTagRow> overlayTagRows = new java.util.ArrayList<>();
    private ListView overlayChannels;
    private OverlayAdapter overlayAdapter;
    private final List<Library.Item> overlayItems = new java.util.ArrayList<>();
    private TextView overlayHeading;
    private TextView overlayCount;
    private TextView overlayStatus;
    private int overlaySectionIndex;
    private String overlayTag;
    private int overlayTotal;
    private int overlayRequest;

    private ExoPlayer player;
    private TextureView videoView;
    private WebView web;
    private String playing;

    /** Where in the current video to start, 0..1, set by Tune In. */
    private float pendingFraction = -1f;
    private boolean paused;
    private boolean resumePlayback = true;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable fade = () -> {
        if (!paused) osd.animate().alpha(0f).setDuration(300).start();
    };
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            handler.postDelayed(this, TICK_MS);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = Library.Session.get();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(build());
        play();
    }

    private View build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        stage = new FrameLayout(this);
        root.addView(stage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        message = Ui.text(this, "", 14f, Ui.MUTED, true);
        message.setGravity(Gravity.CENTER);
        message.setVisibility(View.GONE);
        root.addView(message, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // The on-screen display: a top strip with the section and channel number, and a bottom
        // gradient with the title, the meta line and (for videos) a progress bar.
        osd = new FrameLayout(this);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(Ui.dp(this, 40), Ui.dp(this, 22), Ui.dp(this, 40), Ui.dp(this, 22));
        topBar.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xB3000000, 0x00000000}));
        osdTopLeft = Ui.text(this, "", 11f, 0xCCF4F4F0, true);
        topBar.addView(osdTopLeft);
        View spacer = new View(this);
        topBar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        osdTopRight = Ui.text(this, "", 11f, 0xCCF4F4F0, true);
        topBar.addView(osdTopRight);
        FrameLayout.LayoutParams topParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topParams.gravity = Gravity.TOP;
        osd.addView(topBar, topParams);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(Ui.dp(this, 40), Ui.dp(this, 40), Ui.dp(this, 40), Ui.dp(this, 30));
        bottom.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xF2000000, 0x00000000}));

        osdTitle = Ui.text(this, "", 26f, Ui.WHITE, false);
        osdTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        osdTitle.setSingleLine(true);
        osdTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bottom.addView(osdTitle);

        osdMeta = Ui.text(this, "", 11f, Ui.SIGNAL, true);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = Ui.dp(this, 5);
        bottom.addView(osdMeta, metaParams);

        progressRow = new LinearLayout(this);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        progressRow.setGravity(Gravity.CENTER_VERTICAL);
        bar = new Bar(this);
        progressRow.addView(bar, new LinearLayout.LayoutParams(0, Ui.dp(this, 4), 1f));
        elapsed = Ui.text(this, "0:00", 10f, Ui.WHITE, true);
        elapsed.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams elapsedParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 52), ViewGroup.LayoutParams.WRAP_CONTENT);
        elapsedParams.leftMargin = Ui.dp(this, 12);
        progressRow.addView(elapsed, elapsedParams);
        total = Ui.text(this, "", 10f, Ui.MUTED, true);
        total.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams totalParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 56), ViewGroup.LayoutParams.WRAP_CONTENT);
        totalParams.leftMargin = Ui.dp(this, 4);
        progressRow.addView(total, totalParams);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progressParams.topMargin = Ui.dp(this, 14);
        bottom.addView(progressRow, progressParams);

        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomParams.gravity = Gravity.BOTTOM;
        osd.addView(bottom, bottomParams);

        pausedBadge = Ui.text(this, "PAUSED", 13f, Ui.WHITE, true);
        pausedBadge.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE,
                android.graphics.Typeface.BOLD));
        pausedBadge.setGravity(Gravity.CENTER);
        pausedBadge.setPadding(Ui.dp(this, 22), Ui.dp(this, 12), Ui.dp(this, 22), Ui.dp(this, 12));
        pausedBadge.setBackground(Ui.box(this, 0xE60A0A09, Ui.LINE, 0, 1));
        pausedBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams pausedParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        osd.addView(pausedBadge, pausedParams);

        root.addView(osd, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(buildSidebarOverlay(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return root;
    }

    // ------------------------------------------------------------- playing

    private void play() {
        Library.Item item = session.current();
        if (item == null) {
            showMessage("NO CHANNEL");
            return;
        }
        if (item.id.equals(playing)) return;
        playing = item.id;
        paused = false;
        resumePlayback = true;
        pendingFraction = session.startFraction;
        session.startFraction = -1f;
        updatePausedBadge();
        hideMessage();
        stop();

        if (item.isEmbed()) startEmbed(item);
        else startStream(item);

        updateOsd(item);
        configureProgress(item);
        showOsd();
        updateProgress();
    }

    private void startStream(Library.Item item) {
        Map<String, String> headers = new HashMap<>();
        if (item.referer != null && !item.referer.isEmpty()) headers.put("Referer", item.referer);
        if (item.userAgent != null && !item.userAgent.isEmpty()) headers.put("User-Agent", item.userAgent);

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true);
        if (headers.containsKey("User-Agent")) http.setUserAgent(headers.get("User-Agent"));
        if (!headers.isEmpty()) http.setDefaultRequestProperties(headers);

        String url = item.playableUrl(session.server);
        MediaSource source = "hls".equals(item.type)
                ? new HlsMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(url))
                : new ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(url));

        final ExoPlayer created = new ExoPlayer.Builder(this).build();
        player = created;
        // A TextureView, not the player's SurfaceView: on this TV the SurfaceView's layer is
        // never composited (logcat: "computeScreenBounds - NO PARENT") and the picture stays
        // black. A TextureView draws inside the view hierarchy, which works everywhere.
        videoView = new TextureView(this);
        stage.addView(videoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        created.setVideoTextureView(videoView);

        created.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_READY && pendingFraction > 0) {
                    long duration = created.getDuration();
                    if (duration > 0) created.seekTo((long) (duration * pendingFraction));
                    pendingFraction = -1f;
                } else if (playbackState == Player.STATE_ENDED) {
                    Library.Item current = session.current();
                    if (current != null && !current.isLive) handler.post(() -> step(1));
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                showMessage("NO SIGNAL · " + shortReason(error));
            }
        });
        created.setMediaSource(source);
        created.prepare();
        created.setPlayWhenReady(true);
    }

    private void startEmbed(Library.Item item) {
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.addJavascriptInterface(new Bridge(), "uhfNative");
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return false;
            }
        });
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage message) {
                android.util.Log.d("UhfTvWeb", message.message() + " @" + message.lineNumber());
                return true;
            }
        });

        if ("youtube".equals(item.type)) {
            // YouTube refuses a player loaded as the top document (error 153), and DOM access to a
            // cross-origin frame is impossible. So: an iframe driven by the official IFrame API,
            // on a page whose origin is the server, which is also how the web app does it.
            float fraction = item.isLive ? -1f : pendingFraction;
            pendingFraction = -1f;
            web.loadDataWithBaseURL(session.server + "/", youtubePage(item, fraction), "text/html", "utf-8", null);
        } else {
            pendingFraction = -1f;
            web.loadUrl(item.playableUrl(session.server));
        }

        stage.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        web.requestFocus();
    }

    /** A player with no chrome of its own: the OSD does that job, and the remote drives it. */
    private String youtubePage(Library.Item item, float startFraction) {
        String origin = session.server;
        String fraction = String.format(Locale.US, "%.4f", Math.max(0f, startFraction));
        return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}"
                + "#p{width:100%;height:100%}</style></head><body><div id='p'></div>"
                + "<script src='https://www.youtube.com/iframe_api'></script>"
                + "<script>var player;window.onerror=function(m,s,l){console.log('JSERROR '+m+' '+s+':'+l);};"
                + "function onYouTubeIframeAPIReady(){console.log('API READY');player=new YT.Player('p',{videoId:'" + item.youtubeId + "',"
                + "playerVars:{autoplay:1,controls:0,rel:0,modestbranding:1,playsinline:1,"
                + "iv_load_policy:3,disablekb:1,origin:'" + origin + "'},"
                + "events:{onReady:function(e){e.target.playVideo();e.target.setVolume(100);"
                + "var f=" + fraction + ";if(f>0){setTimeout(function(){try{var d=player.getDuration();if(d>0)player.seekTo(d*f,true);}catch(err){}},500);}},"
                + "onStateChange:function(e){if(e.data===1&&window.uhfNative)uhfNative.playing();"
                + "if(e.data===0&&window.uhfNative)uhfNative.ended();},"
                + "onError:function(e){if(window.uhfNative)uhfNative.youtubeError(e.data);}}});}"
                + "window.uhf={"
                + "toggle:function(){if(!player)return;"
                + "player.getPlayerState()===1?player.pauseVideo():player.playVideo();},"
                + "play:function(){if(player)player.playVideo();},"
                + "pause:function(){if(player)player.pauseVideo();},"
                + "state:function(){if(!player)return null;return {t:player.getCurrentTime(),d:player.getDuration(),s:player.getPlayerState()};},"
                + "seek:function(d){if(!player)return;"
                + "player.seekTo(Math.max(0,player.getCurrentTime()+d),true);}};"
                + "</script></body></html>";
    }

    /**
     * YouTube's own verdict on a video: 100 is gone, 101 and 150 mean the owner does not allow it
     * to be embedded. Either way there is nothing to watch here, so the dial moves on.
     */
    private final class Bridge {
        @JavascriptInterface
        public void youtubeError(final int code) {
            runOnUiThread(() -> {
                if (code != 100 && code != 101 && code != 150) {
                    showMessage("NO SIGNAL · YOUTUBE " + code);
                    return;
                }
                if (++skipped > 5) {
                    skipped = 0;
                    showMessage("NOTHING PLAYABLE IN THIS SECTION");
                    return;
                }
                showMessage("UNAVAILABLE · SKIPPING");
                step(1);
            });
        }

        @JavascriptInterface
        public void playing() {
            runOnUiThread(() -> skipped = 0);
        }

        @JavascriptInterface
        public void ended() {
            runOnUiThread(() -> {
                Library.Item current = session.current();
                if (current != null && "youtube".equals(current.type)) step(1);
            });
        }
    }

    /** Consecutive videos YouTube refused; a cap keeps a wall of them from spinning forever. */
    private int skipped;

    private void stop() {
        if (player != null) {
            player.release();
            player = null;
        }
        if (videoView != null) {
            stage.removeView(videoView);
            videoView = null;
        }
        if (web != null) {
            stage.removeView(web);
            web.destroy();
            web = null;
        }
    }

    /** Moves through the section; loads the next page when the dial runs past what we have. */
    private void step(int delta) {
        if (session.items.isEmpty()) return;
        int next = session.index + delta;
        if (next < 0) {
            next = 0;
        } else if (session.total > 0 && next >= session.total) {
            next = session.total - 1;
        }
        if (next == session.index) {
            showOsd();
            return;
        }
        session.index = next;
        if (next >= session.items.size()) {
            session.ensure(next, (ignored, error) -> {
                if (error != null) showMessage("NO SIGNAL · " + error);
                else play();
            });
            showOsd();
            return;
        }
        play();
    }

    private void togglePlay() {
        if (player != null) {
            boolean play = !player.getPlayWhenReady();
            player.setPlayWhenReady(play);
            paused = !play;
            updatePausedBadge();
            showOsd();
        } else if (web != null) {
            paused = !paused;
            web.evaluateJavascript("window.uhf&&window.uhf." + (paused ? "pause" : "play") + "()", null);
            updatePausedBadge();
            showOsd();
        }
    }

    private void seek(int seconds) {
        Library.Item item = session.current();
        if (item == null || item.isLive) return;
        if (player != null) {
            player.seekTo(Math.max(0, player.getCurrentPosition() + seconds * 1000L));
            showOsd();
            updateProgress();
        } else if (web != null && "youtube".equals(item.type)) {
            web.evaluateJavascript("window.uhf&&window.uhf.seek(" + seconds + ")", null);
            showOsd();
        }
    }

    // ----------------------------------------------------------------- osd

    private void updateOsd(Library.Item item) {
        String origin = session.origin == null ? "" : session.origin;
        int count = session.total > 0 ? session.total : session.items.size();
        String channel = String.format(Locale.US, "CH %03d / %d", session.index + 1, count);
        osdTopLeft.setText(origin.isEmpty() ? "UHF TV" : origin);
        osdTopRight.setText(channel);

        osdTitle.setText(item.title);
        StringBuilder meta = new StringBuilder();
        if (item.channel != null && !item.channel.isEmpty()) meta.append(item.channel.toUpperCase());
        else meta.append(item.type == null ? "" : item.type.toUpperCase());
        if (item.isLive) meta.append("  ·  LIVE");
        else if (!"iframe".equals(item.type)) meta.append("  ·  AUTO NEXT");
        osdMeta.setText(meta.toString());
    }

    /** The progress bar only applies to videos we can measure (streams and YouTube). */
    private void configureProgress(Library.Item item) {
        boolean show = !item.isLive && (!item.isEmbed() || "youtube".equals(item.type));
        progressRow.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        bar.setFraction(0f);
        elapsed.setText("0:00");
        total.setText(item.durationSeconds > 0 ? clock(item.durationSeconds) : "");
    }

    private void updateProgress() {
        Library.Item item = session.current();
        if (item == null || item.isLive || progressRow.getVisibility() != View.VISIBLE) return;
        if (player != null) {
            long duration = player.getDuration();
            long position = player.getCurrentPosition();
            if (duration > 0) setProgress(position, duration);
        } else if (web != null && "youtube".equals(item.type)) {
            web.evaluateJavascript("(window.uhf&&window.uhf.state)?window.uhf.state():null", value -> {
                if (value == null || value.isEmpty() || "null".equals(value)) return;
                try {
                    JSONObject state = new JSONObject(value);
                    double duration = state.optDouble("d", 0);
                    double position = state.optDouble("t", 0);
                    if (duration > 0 && !Double.isNaN(duration)) {
                        setProgress((long) (position * 1000), (long) (duration * 1000));
                    }
                } catch (Exception ignored) {
                    // Not a state reply (for example "null").
                }
            });
        }
    }

    private void setProgress(long positionMs, long durationMs) {
        bar.setFraction((float) positionMs / (float) durationMs);
        elapsed.setText(clock((int) (positionMs / 1000)));
        total.setText(clock((int) (durationMs / 1000)));
    }

    private void updatePausedBadge() {
        pausedBadge.setVisibility(paused ? View.VISIBLE : View.GONE);
    }

    private void showOsd() {
        osd.animate().cancel();
        osd.setAlpha(1f);
        osd.setVisibility(View.VISIBLE);
        handler.removeCallbacks(fade);
        if (!paused) handler.postDelayed(fade, OSD_MILLIS);
    }

    private void showMessage(String text) {
        message.setText(text.toUpperCase());
        message.setTextColor(Ui.MUTED);
        message.setVisibility(View.VISIBLE);
        osd.setAlpha(0f);
    }

    private void hideMessage() {
        message.setVisibility(View.GONE);
    }

    private boolean isYouTube() {
        Library.Item item = session.current();
        return item != null && "youtube".equals(item.type);
    }

    private static String clock(int seconds) {
        int hours = seconds / 3600;
        int minutes = (seconds % 3600) / 60;
        int rest = seconds % 60;
        if (hours > 0) return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest);
        return String.format(Locale.US, "%d:%02d", minutes, rest);
    }

    private static String shortReason(PlaybackException error) {
        String name = error.getErrorCodeName();
        return name == null ? "PLAYBACK FAILED" : name.replace('_', ' ');
    }

    /** The playback bar: a hairline track and a solid white fill, square corners like the web. */
    private static final class Bar extends View {
        private float fraction;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        Bar(Context context) {
            super(context);
            track.setColor(0x55F4F4F0);
            fill.setColor(Ui.WHITE);
        }

        void setFraction(float value) {
            float next = Math.max(0f, Math.min(1f, value));
            if (Math.abs(next - fraction) < 0.0005f) return;
            fraction = next;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float height = getHeight();
            canvas.drawRect(0, 0, getWidth(), height, track);
            if (fraction > 0f) {
                canvas.drawRect(0, 0, Math.max(height * 0.5f, getWidth() * fraction), height, fill);
            }
        }
    }

    // ------------------------------------------------------- channel sidebar

    /** The sidebar + channel list that slides over the picture when LEFT is pressed. */
    private View buildSidebarOverlay() {
        sidebarOverlay = new FrameLayout(this);
        sidebarOverlay.setBackgroundColor(0xB30A0A09);
        sidebarOverlay.setVisibility(View.GONE);
        sidebarOverlay.setClickable(true);

        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackgroundColor(0xF50A0A09);

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        View mark = Ui.mark(this);
        brand.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 24)));
        TextView uhf = Ui.text(this, "UHF", 22f, Ui.WHITE, false);
        uhf.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        uhf.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams uhfParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uhfParams.leftMargin = Ui.dp(this, 8);
        brand.addView(uhf, uhfParams);
        TextView tv = Ui.text(this, "TV", 13f, Ui.MUTED, false);
        LinearLayout.LayoutParams tvParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tvParams.leftMargin = Ui.dp(this, 4);
        brand.addView(tv, tvParams);
        left.addView(brand, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        left.addView(rule(Ui.LINE));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        scroll.setFocusableInTouchMode(false);
        overlaySections = new LinearLayout(this);
        overlaySections.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(overlaySections, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        left.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        left.addView(rule(Ui.LINE));
        TextView hint = Ui.text(this, "BACK  ·  LEFT TO CLOSE", 9f, Ui.FAINT, true);
        hint.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9));
        left.addView(hint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        columns.addView(left, new LinearLayout.LayoutParams(
                Ui.dp(this, 240), ViewGroup.LayoutParams.MATCH_PARENT));
        View divider = new View(this);
        divider.setBackgroundColor(Ui.LINE);
        columns.addView(divider, new LinearLayout.LayoutParams(
                Ui.dp(this, 1), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackgroundColor(0xE60A0A09);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        overlayHeading = Ui.text(this, "", 12f, Ui.WHITE, true);
        overlayHeading.setSingleLine(true);
        overlayHeading.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(overlayHeading, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        overlayCount = Ui.text(this, "", 10f, Ui.MUTED, true);
        head.addView(overlayCount);
        right.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        right.addView(rule(Ui.LINE));

        FrameLayout body = new FrameLayout(this);
        overlayChannels = new ListView(this);
        overlayChannels.setId(View.generateViewId());
        overlayChannels.setBackgroundColor(Color.TRANSPARENT);
        overlayChannels.setDivider(new ColorDrawable(Ui.LINE));
        overlayChannels.setDividerHeight(Ui.dp(this, 1));
        overlayChannels.setSelector(new ColorDrawable(0));
        overlayChannels.setCacheColorHint(Color.TRANSPARENT);
        overlayChannels.setItemsCanFocus(false);
        overlayChannels.setPadding(0, 0, 0, Ui.dp(this, 20));
        overlayChannels.setClipToPadding(false);
        overlayChannels.setVerticalScrollBarEnabled(false);
        overlayAdapter = new OverlayAdapter();
        overlayChannels.setAdapter(overlayAdapter);
        overlayChannels.setOnItemClickListener((parent, view, position, id) -> pickOverlayItem(position));
        body.addView(overlayChannels, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlayStatus = Ui.text(this, "", 12f, Ui.MUTED, true);
        overlayStatus.setGravity(Gravity.CENTER);
        overlayStatus.setSingleLine(false);
        overlayStatus.setPadding(Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24));
        overlayStatus.setVisibility(View.GONE);
        body.addView(overlayStatus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        right.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        columns.addView(right, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        sidebarOverlay.addView(columns, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return sidebarOverlay;
    }

    private View rule(int color) {
        View line = new View(this);
        line.setBackgroundColor(color);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
        return line;
    }

    private void openSidebar() {
        if (sidebarOverlay == null || session.sections.isEmpty()) return;
        overlaySectionIndex = Math.max(0, Math.min(session.sectionIndex, session.sections.size() - 1));
        overlayTag = session.tag;
        overlayFocusListPending = false;
        buildOverlayNav();
        rebuildOverlayTags(session.sections.get(overlaySectionIndex));

        boolean same = !session.pick && overlaySectionIndex == session.sectionIndex
                && (overlayTag == null ? session.tag == null : overlayTag.equals(session.tag));
        if (same && !session.items.isEmpty() && session.total > 0) {
            overlayRequest++;
            overlayItems.clear();
            overlayItems.addAll(session.items);
            overlayTotal = session.total;
            overlayAdapter.notifyDataSetChanged();
            overlayStatus.setVisibility(View.GONE);
            refreshOverlayMeta();
            overlayChannels.setSelection(Math.max(0, Math.min(session.index, overlayItems.size() - 1)));
        } else {
            loadOverlayItems();
        }

        sidebarOverlay.setVisibility(View.VISIBLE);
        osd.animate().cancel();
        handler.removeCallbacks(fade);
        osd.setAlpha(0f);
        if (!overlayNavRows.isEmpty()) overlayNavRows.get(overlaySectionIndex).requestFocus();
    }

    private void closeSidebar() {
        if (sidebarOverlay == null || sidebarOverlay.getVisibility() != View.VISIBLE) return;
        overlayRequest++;
        sidebarOverlay.setVisibility(View.GONE);
        showOsd();
    }

    private void buildOverlayNav() {
        overlaySections.removeAllViews();
        overlayNavRows.clear();
        overlayTagRows.clear();
        overlayTagBox = null;

        String lastGroup = null;
        for (int i = 0; i < session.sections.size(); i++) {
            Library.Section section = session.sections.get(i);
            if (section.group != null && !section.group.equals(lastGroup)) {
                TextView heading = Ui.text(this, section.group, 9f, Ui.SIGNAL, true);
                heading.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 4));
                overlaySections.addView(heading, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                overlaySections.addView(rule(Ui.LINE));
            }
            lastGroup = section.group;
            OverlayNavRow row = new OverlayNavRow(i, section);
            overlaySections.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            overlayNavRows.add(row);
            overlaySections.addView(rule(Ui.LINE));
        }
        refreshOverlaySelection();
    }

    private void refreshOverlaySelection() {
        for (int i = 0; i < overlayNavRows.size(); i++) {
            overlayNavRows.get(i).setSelected(i == overlaySectionIndex);
            overlayNavRows.get(i).setNextFocusRightId(overlayChannels.getId());
        }
        overlayChannels.setNextFocusLeftId(activeOverlayNavId());
    }

    private void selectOverlaySection(int index, boolean fromFocus) {
        if (index < 0 || index >= session.sections.size()) return;
        boolean changed = index != overlaySectionIndex;
        overlaySectionIndex = index;
        if (changed) overlayTag = null;
        refreshOverlaySelection();
        if (!changed) return;
        rebuildOverlayTags(session.sections.get(index));
        loadOverlayItems();
    }

    private void stepOverlaySection(int delta) {
        if (session.sections.isEmpty()) return;
        int next = Math.max(0, Math.min(overlaySectionIndex + delta, session.sections.size() - 1));
        if (next == overlaySectionIndex) return;
        if (next < overlayNavRows.size()) overlayNavRows.get(next).requestFocus();
        else selectOverlaySection(next, false);
    }

    private void rebuildOverlayTags(Library.Section section) {
        if (overlayTagBox != null) {
            overlaySections.removeView(overlayTagBox);
            overlayTagBox = null;
        }
        overlayTagRows.clear();
        if (section == null || section.tags.isEmpty() || overlayNavRows.isEmpty()) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
        for (int i = -1; i < section.tags.size(); i++) {
            String id = i < 0 ? null : section.tags.get(i).id;
            String label = i < 0 ? "All" : section.tags.get(i).label;
            OverlayTagRow row = new OverlayTagRow(id, label);
            box.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            overlayTagRows.add(row);
        }
        int active = Math.max(0, Math.min(overlaySectionIndex, overlayNavRows.size() - 1));
        int at = overlaySections.indexOfChild(overlayNavRows.get(active)) + 1;
        overlaySections.addView(box, at);
        overlayTagBox = box;
        for (OverlayTagRow row : overlayTagRows) row.setNextFocusRightId(overlayChannels.getId());
        refreshOverlaySelection();
    }

    private void chooseOverlayTag(String id) {
        overlayTag = id;
        for (OverlayTagRow row : overlayTagRows) {
            boolean selected = row.tagId == null ? overlayTag == null : row.tagId.equals(overlayTag);
            row.setSelected(selected);
            row.paintBar(selected);
        }
        overlayFocusListPending = true;
        loadOverlayItems();
    }

    private void loadOverlayItems() {
        if (session.sections.isEmpty()) return;
        final int seq = ++overlayRequest;
        Library.Section section = session.sections.get(overlaySectionIndex);
        overlayItems.clear();
        overlayTotal = 0;
        overlayAdapter.notifyDataSetChanged();
        overlayStatus.setTextColor(Ui.MUTED);
        overlayStatus.setText("LOADING…");
        overlayStatus.setVisibility(View.VISIBLE);
        refreshOverlayMeta();
        String url = Library.itemsUrl(session.server, section.id, overlayTag, session.quick, 0,
                Library.Session.PAGE);
        Api.get(url, Library::page, (page, error) -> {
            if (seq != overlayRequest) return;
            if (error != null) {
                overlayStatus.setTextColor(Ui.SIGNAL);
                overlayStatus.setText("NO SIGNAL · " + error.toUpperCase());
                overlayStatus.setVisibility(View.VISIBLE);
                return;
            }
            overlayItems.addAll(page.items);
            overlayTotal = page.total;
            overlayAdapter.notifyDataSetChanged();
            overlayChannels.setSelection(0);
            if (overlayItems.isEmpty()) {
                overlayStatus.setTextColor(Ui.MUTED);
                overlayStatus.setText("NOTHING HERE YET");
                overlayStatus.setVisibility(View.VISIBLE);
            } else {
                overlayStatus.setVisibility(View.GONE);
            }
            refreshOverlayMeta();
            if (overlayFocusListPending && !overlayItems.isEmpty()) {
                overlayFocusListPending = false;
                requestOverlayListFocus();
            }
        });
    }

    private void refreshOverlayMeta() {
        if (session.sections.isEmpty() || overlayHeading == null) return;
        Library.Section section = session.sections.get(Math.max(0, Math.min(overlaySectionIndex,
                session.sections.size() - 1)));
        String tagLabel = null;
        if (overlayTag != null) {
            for (Library.Tag tag : section.tags) {
                if (overlayTag.equals(tag.id)) {
                    tagLabel = tag.label;
                    break;
                }
            }
        }
        overlayHeading.setText(section.label + (tagLabel == null ? "" : "  ·  " + tagLabel));
        if (overlayStatus.getVisibility() == View.VISIBLE && overlayItems.isEmpty()) {
            overlayCount.setText("");
            return;
        }
        int count = overlayTotal > 0 ? overlayTotal : overlayItems.size();
        overlayCount.setText(String.format(Locale.US, "%,d", count) + (count == 1 ? " ITEM" : " ITEMS"));
    }

    private void requestOverlayListFocus() {
        if (overlayAdapter.getCount() == 0) return;
        overlayChannels.post(() -> {
            overlayChannels.requestFocus();
            if (overlayChannels.getSelectedItemPosition() < 0) overlayChannels.setSelection(0);
        });
    }

    private void pickOverlayItem(int position) {
        if (position < 0 || position >= overlayItems.size() || session.sections.isEmpty()) return;
        Library.Item chosen = overlayItems.get(position);
        Library.Section section = session.sections.get(Math.max(0, Math.min(overlaySectionIndex,
                session.sections.size() - 1)));
        session.adoptSection(overlaySectionIndex, overlayTag, overlayItems, overlayTotal,
                section.label, position);
        overlayFocusListPending = false;
        closeSidebar();
        if (chosen.id.equals(playing)) {
            showOsd();
            return;
        }
        play();
    }

    private int activeOverlayNavId() {
        if (overlayNavRows.isEmpty()) return View.NO_ID;
        int at = Math.max(0, Math.min(overlaySectionIndex, overlayNavRows.size() - 1));
        return overlayNavRows.get(at).getId();
    }

    private boolean overlayFocusListPending;

    private class OverlayNavRow extends LinearLayout {
        final int index;
        final View focusBar;

        OverlayNavRow(int index, Library.Section section) {
            super(PlayerActivity.this);
            this.index = index;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClickable(true);
            setId(View.generateViewId());
            setBackground(Ui.navRowBackground(PlayerActivity.this));
            setPadding(0, Ui.dp(PlayerActivity.this, 10), 0, Ui.dp(PlayerActivity.this, 10));

            focusBar = new View(PlayerActivity.this);
            addView(focusBar, new LinearLayout.LayoutParams(
                    Ui.dp(PlayerActivity.this, 4), ViewGroup.LayoutParams.MATCH_PARENT));

            TextView label = Ui.text(PlayerActivity.this, section.label, 12f, Ui.DIM, true);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextColor(Ui.navTextColors());
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelParams.leftMargin = Ui.dp(PlayerActivity.this, 10);
            labelParams.rightMargin = Ui.dp(PlayerActivity.this, 6);
            addView(label, labelParams);

            TextView count = Ui.text(PlayerActivity.this, String.valueOf(section.count), 9f, Ui.DIM, true);
            count.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            count.setTextColor(Ui.navTextColors());
            count.setIncludeFontPadding(false);
            count.setAlpha(0.72f);
            LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            countParams.rightMargin = Ui.dp(PlayerActivity.this, 12);
            addView(count, countParams);

            setOnFocusChangeListener((v, hasFocus) -> {
                focusBar.setBackgroundColor(hasFocus ? Ui.SIGNAL : 0x00000000);
                if (hasFocus) selectOverlaySection(this.index, true);
            });
            setOnClickListener(v -> {
                selectOverlaySection(this.index, true);
                overlayFocusListPending = true;
                if (!overlayItems.isEmpty()) requestOverlayListFocus();
            });
        }
    }

    private class OverlayTagRow extends LinearLayout {
        final String tagId;
        final View bar;
        final TextView label;

        OverlayTagRow(String id, String text) {
            super(PlayerActivity.this);
            tagId = id;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClickable(true);
            setId(View.generateViewId());
            setBackground(Ui.tagRowBackground(PlayerActivity.this));
            setPadding(0, Ui.dp(PlayerActivity.this, 7), 0, Ui.dp(PlayerActivity.this, 7));

            bar = new View(PlayerActivity.this);
            addView(bar, new LinearLayout.LayoutParams(
                    Ui.dp(PlayerActivity.this, 4), ViewGroup.LayoutParams.MATCH_PARENT));

            label = Ui.text(PlayerActivity.this, text, 12.5f, Ui.MUTED, false);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextColor(Ui.tagTextColors());
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelParams.leftMargin = Ui.dp(PlayerActivity.this, 16);
            labelParams.rightMargin = Ui.dp(PlayerActivity.this, 10);
            addView(label, labelParams);

            boolean selected = id == null ? overlayTag == null : id.equals(overlayTag);
            setSelected(selected);
            paintBar(selected);
            setOnClickListener(v -> {
                chooseOverlayTag(tagId);
                if (!overlayItems.isEmpty()) requestOverlayListFocus();
            });
        }

        void paintBar(boolean selected) {
            bar.setBackgroundColor(selected ? Ui.SIGNAL : 0x00000000);
        }
    }

    private class OverlayAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return overlayItems.size();
        }

        @Override
        public Object getItem(int position) {
            return overlayItems.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            OverlayRow row = convertView instanceof OverlayRow ? (OverlayRow) convertView : new OverlayRow();
            row.bind(overlayItems.get(position), position);
            return row;
        }
    }

    /** A compact channel row for the playing sidebar; the same look as the library list. */
    private class OverlayRow extends LinearLayout {
        private final View bar;
        private final ImageView thumb;
        private final TextView title;
        private final TextView liveBadge;
        private final TextView duration;
        private final TextView channel;

        OverlayRow() {
            super(PlayerActivity.this);
            setOrientation(HORIZONTAL);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setBackground(Ui.listRowBackground(PlayerActivity.this));

            bar = new View(PlayerActivity.this);
            addView(bar, new LinearLayout.LayoutParams(
                    Ui.dp(PlayerActivity.this, 4), ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout inner = new LinearLayout(PlayerActivity.this);
            inner.setOrientation(HORIZONTAL);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.setPadding(Ui.dp(PlayerActivity.this, 8), Ui.dp(PlayerActivity.this, 8),
                    Ui.dp(PlayerActivity.this, 12), Ui.dp(PlayerActivity.this, 8));

            FrameLayout thumbFrame = new FrameLayout(PlayerActivity.this);
            thumbFrame.setBackground(Ui.box(PlayerActivity.this, Ui.PANEL, Ui.LINE, 0, 1));
            thumbFrame.setPadding(Ui.dp(PlayerActivity.this, 1), Ui.dp(PlayerActivity.this, 1),
                    Ui.dp(PlayerActivity.this, 1), Ui.dp(PlayerActivity.this, 1));
            thumb = new ImageView(PlayerActivity.this);
            thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
            thumb.setBackgroundColor(Ui.PANEL);
            thumbFrame.addView(thumb, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            inner.addView(thumbFrame, new LinearLayout.LayoutParams(
                    Ui.dp(PlayerActivity.this, 92), Ui.dp(PlayerActivity.this, 52)));

            LinearLayout words = new LinearLayout(PlayerActivity.this);
            words.setOrientation(VERTICAL);
            title = Ui.text(PlayerActivity.this, "", 15f, Ui.DIM, false);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setIncludeFontPadding(false);
            title.setLineSpacing(0, 0.96f);
            words.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout metaRow = new LinearLayout(PlayerActivity.this);
            metaRow.setOrientation(HORIZONTAL);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);
            liveBadge = Ui.text(PlayerActivity.this, "LIVE", 8.5f, Ui.BLACK, true);
            liveBadge.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE,
                    android.graphics.Typeface.BOLD));
            liveBadge.setGravity(Gravity.CENTER);
            liveBadge.setPadding(Ui.dp(PlayerActivity.this, 4), Ui.dp(PlayerActivity.this, 1),
                    Ui.dp(PlayerActivity.this, 4), Ui.dp(PlayerActivity.this, 1));
            liveBadge.setBackground(Ui.rounded(PlayerActivity.this, Ui.SIGNAL, 0));
            liveBadge.setIncludeFontPadding(false);
            LinearLayout.LayoutParams liveParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            liveParams.rightMargin = Ui.dp(PlayerActivity.this, 7);
            metaRow.addView(liveBadge, liveParams);

            duration = metaText();
            channel = metaText();
            channel.setEllipsize(TextUtils.TruncateAt.END);
            channel.setMaxWidth(Ui.dp(PlayerActivity.this, 260));
            metaRow.addView(duration);
            metaRow.addView(channel);

            LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            metaParams.topMargin = Ui.dp(PlayerActivity.this, 4);
            words.addView(metaRow, metaParams);

            LinearLayout.LayoutParams wordsParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            wordsParams.leftMargin = Ui.dp(PlayerActivity.this, 12);
            inner.addView(words, wordsParams);

            addView(inner, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            boolean active = isSelected() || isFocused();
            if (bar != null) bar.setBackgroundColor(active ? Ui.SIGNAL : 0x00000000);
            if (title != null) title.setTextColor(active ? Ui.WHITE : Ui.DIM);
        }

        private TextView metaText() {
            TextView view = Ui.text(PlayerActivity.this, "", 9.5f, Ui.MUTED, true);
            view.setSingleLine(true);
            view.setIncludeFontPadding(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.rightMargin = Ui.dp(PlayerActivity.this, 7);
            view.setLayoutParams(params);
            return view;
        }

        private void paint(boolean focused) {
            bar.setBackgroundColor(focused ? Ui.SIGNAL : 0x00000000);
            title.setTextColor(focused ? Ui.WHITE : Ui.DIM);
        }

        void bind(Library.Item item, int position) {
            title.setText(item.title);
            liveBadge.setVisibility(item.isLive ? View.VISIBLE : View.GONE);
            if (item.durationSeconds > 0) {
                duration.setText(clock(item.durationSeconds));
                duration.setVisibility(View.VISIBLE);
            } else {
                duration.setVisibility(View.GONE);
            }
            String name = item.channel == null || item.channel.isEmpty() ? "" : item.channel;
            channel.setText(name);
            channel.setVisibility(name.isEmpty() ? View.GONE : View.VISIBLE);

            String url = !item.youtubeId.isEmpty()
                    ? "https://i.ytimg.com/vi/" + item.youtubeId + "/mqdefault.jpg"
                    : item.logo;
            thumb.setScaleType(item.youtubeId.isEmpty()
                    ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            if (url == null || url.isEmpty()) thumb.setImageDrawable(null);
            else ImageLoader.into(thumb, url);

            refreshDrawableState();
        }
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (sidebarOverlay != null && sidebarOverlay.getVisibility() == View.VISIBLE) {
                switch (event.getKeyCode()) {
                    case KeyEvent.KEYCODE_BACK:
                        closeSidebar();
                        return true;
                    case KeyEvent.KEYCODE_CHANNEL_UP:
                    case KeyEvent.KEYCODE_PAGE_UP:
                        stepOverlaySection(-1);
                        return true;
                    case KeyEvent.KEYCODE_CHANNEL_DOWN:
                    case KeyEvent.KEYCODE_PAGE_DOWN:
                        stepOverlaySection(1);
                        return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT: {
                        View focused = getCurrentFocus();
                        if (focused instanceof OverlayNavRow || focused instanceof OverlayTagRow) {
                            closeSidebar();
                            return true;
                        }
                        return super.dispatchKeyEvent(event);
                    }
                    case KeyEvent.KEYCODE_MENU:
                    case KeyEvent.KEYCODE_SETTINGS:
                        closeSidebar();
                        startActivity(new android.content.Intent(this, SetupActivity.class));
                        return true;
                    case KeyEvent.KEYCODE_SEARCH:
                        closeSidebar();
                        return true;
                    default:
                        // D-pad, OK and BACK-to-leave are handled by the overlay's own rows.
                        return super.dispatchKeyEvent(event);
                }
            }
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_CHANNEL_UP:
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    step(-1);
                    return true;
                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    step(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_PAGE_UP:
                    step(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_PAGE_DOWN:
                    step(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    openSidebar();
                    return true;
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    seek(-10);
                    return true;
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    seek(10);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (web == null || isYouTube()) {
                        seek(10);
                        return true;
                    }
                    break;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                case KeyEvent.KEYCODE_SPACE:
                    togglePlay();
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (osd.getAlpha() > 0f) {
                        handler.removeCallbacks(fade);
                        osd.animate().cancel();
                        osd.animate().alpha(0f).setDuration(150).start();
                    } else {
                        showOsd();
                    }
                    return true;
                case KeyEvent.KEYCODE_SEARCH:
                    finish();
                    return true;
                case KeyEvent.KEYCODE_MENU:
                case KeyEvent.KEYCODE_SETTINGS:
                    startActivity(new android.content.Intent(this, SetupActivity.class));
                    return true;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        if (player != null) {
            resumePlayback = player.getPlayWhenReady();
            player.setPlayWhenReady(false);
        }
        if (web != null) {
            if (isYouTube()) web.evaluateJavascript("window.uhf&&window.uhf.pause&&window.uhf.pause()", null);
            web.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        if (player != null && !isFinishing()) player.setPlayWhenReady(resumePlayback && !paused);
        if (web != null && !paused && isYouTube()) {
            web.evaluateJavascript("window.uhf&&window.uhf.play&&window.uhf.play()", null);
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stop();
        super.onDestroy();
    }
}
