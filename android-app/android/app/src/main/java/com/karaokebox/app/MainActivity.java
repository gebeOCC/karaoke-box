package com.karaokebox.app;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.webkit.WebView;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.splashscreen.SplashScreenViewProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    // The logo splash stays on top until the page has drawn its own loading screen underneath it
    // (the same logo in the same place), then fades away. So the start goes
    // splash -> "Loading your songs" -> song list, with no white or blank screen in between.
    private SplashScreenViewProvider splashView; // the splash, once Android hands it to the app
    private boolean pageShown = false;           // the page's first picture is ready

    // Status bar height and notch widths, in CSS pixels, for the page (see pushInsets).
    private int barTop = 0, cutLeft = 0, cutRight = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splash = SplashScreen.installSplashScreen(this);
        splash.setOnExitAnimationListener(view -> {
            splashView = view;
            if (pageShown) hideSplash();
        });

        registerPlugin(FolderPlugin.class); // the remembered songs folder
        super.onCreate(savedInstanceState);
        // Draw behind the status bar and navigation bar, with white icons: the app is always dark, so the
        // icons must not follow the phone's light mode (which also re-applies when the phone is turned).
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT));
        // A karaoke box keeps the screen on while it is open.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WebView web = bridge.getWebView();
        // Dark behind the page while it loads (the WebView's default is white).
        web.setBackgroundColor(ContextCompat.getColor(this, R.color.kb_bg));
        // The next reserved song starts on its own, without a tap.
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        // Serve the song list and song files of the remembered folder to the page, say when the page
        // is on screen so the splash can leave, and give each new page the status bar and notch sizes.
        bridge.setWebViewClient(new KaraokeWebViewClient(bridge, this::pageReady, this::pushInsets));
        // If the page is slow, the splash leaves after 6 seconds anyway.
        new Handler(Looper.getMainLooper()).postDelayed(this::pageReady, 6000);

        // The status bar (time, battery) stays visible, drawn over the top of the page, and the page also
        // reaches into the camera notch when the phone is held sideways. Only the navigation bar and the
        // keyboard push the page in. The page keeps its text and buttons clear of the status bar and the
        // notch using the sizes from pushInsets. (capacitor.config.json turns Capacitor's own padding off.)
        ViewCompat.setOnApplyWindowInsetsListener(getWindow().getDecorView(), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets cut = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean keyboard = insets.isVisible(WindowInsetsCompat.Type.ime());
            int bottom = Math.max(bars.bottom, cut.bottom);
            v.setPadding(bars.left, 0, bars.right, keyboard ? Math.max(ime.bottom, bottom) : bottom);

            float d = getResources().getDisplayMetrics().density;
            barTop = (int) Math.ceil(Math.max(bars.top, cut.top) / d);
            cutLeft = (int) Math.ceil(Math.max(0, cut.left - bars.left) / d);
            cutRight = (int) Math.ceil(Math.max(0, cut.right - bars.right) / d);
            pushInsets();

            // The page handles these itself, so the WebView is told they are 0 (not "consumed",
            // which would stop the WebView noticing later changes).
            return new WindowInsetsCompat.Builder(insets)
                .setInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout(), Insets.NONE)
                .build();
        });
    }

    /** Hands the status bar height and notch widths to the page as CSS variables. */
    private void pushInsets() {
        WebView web = bridge == null ? null : bridge.getWebView();
        if (web == null) return;
        web.evaluateJavascript(
            "(function(s){s.setProperty('--bar-t','" + barTop + "px');" +
            "s.setProperty('--cut-l','" + cutLeft + "px');" +
            "s.setProperty('--cut-r','" + cutRight + "px');})(document.documentElement.style)",
            null
        );
    }

    /** Called on the main thread when the page's loading screen (or song list) is ready to be seen. */
    private void pageReady() {
        pageShown = true;
        hideSplash();
    }

    private void hideSplash() {
        SplashScreenViewProvider v = splashView;
        if (v == null) return; // not handed over yet: done when it is
        splashView = null;
        v.getView().animate().alpha(0f).setDuration(250).withEndAction(v::remove).start();
    }
}
