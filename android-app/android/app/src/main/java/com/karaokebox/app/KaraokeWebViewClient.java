package com.karaokebox.app;

import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeWebViewClient;

/**
 * Capacitor's WebView client, plus the app's own addresses under https://localhost/_kb_/:
 * the song list and the song files of the remembered folder (see FolderPlugin.serve).
 * It also tells MainActivity when a page starts showing (to hand it the status bar and notch sizes)
 * and when the first page is ready to be seen (so the splash can leave).
 */
public class KaraokeWebViewClient extends BridgeWebViewClient {

    private final Bridge bridge;
    private Runnable onShown;      // run once, when the first page is ready to draw
    private final Runnable onPage; // run each time a page starts showing

    public KaraokeWebViewClient(Bridge bridge, Runnable onShown, Runnable onPage) {
        super(bridge);
        this.bridge = bridge;
        this.onShown = onShown;
        this.onPage = onPage;
    }

    @Override
    public void onPageCommitVisible(WebView view, String url) {
        super.onPageCommitVisible(view, url);
        onPage.run();
    }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        Uri url = request.getUrl();
        String path = url.getPath();
        if (path != null && path.startsWith("/_kb_/") && "localhost".equals(url.getHost())) {
            return FolderPlugin.serve(bridge.getContext(), url, request.getRequestHeaders());
        }
        return super.shouldInterceptRequest(view, request);
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        onPage.run();
        if (onShown == null) return;
        // Wait until the page's first picture (its loading screen) is ready to draw; at most 2 seconds.
        view.postVisualStateCallback(0, new WebView.VisualStateCallback() {
            @Override
            public void onComplete(long requestId) {
                shown();
            }
        });
        view.postDelayed(this::shown, 2000);
    }

    private void shown() {
        Runnable r = onShown;
        onShown = null;
        if (r != null) r.run();
    }
}
