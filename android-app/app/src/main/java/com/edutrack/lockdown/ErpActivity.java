package com.edutrack.lockdown;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class ErpActivity extends Activity {
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Apply lockdown window mode (fullscreen, keeping screen on, etc.) if lockdown is active
        if (AppConfig.lockdownEnabled(this)) {
            applyLockdownWindowMode(true);
        }

        webView = new WebView(this);
        setContentView(webView);

        setupWebView();
        webView.loadUrl("https://edutrack2.vercel.app/login");
    }

    private void setupWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        
        // Session storage / cookies settings
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        // Use custom JavascriptInterface to save/load credentials
        webView.addJavascriptInterface(new ErpJavaScriptInterface(this), "AndroidApp");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectAutofillScript();
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                view.loadUrl(url);
                return true;
            }
        });
    }

    private void injectAutofillScript() {
        String js = "(function() {\n" +
                "    // Check every second for login inputs (to handle React client-side routing)\n" +
                "    if (!window.__erpIntervalId) {\n" +
                "        window.__erpIntervalId = setInterval(function() {\n" +
                "            var emailInput = document.querySelector('input[type=\"email\"]');\n" +
                "            var passwordInput = document.querySelector('input[type=\"password\"]');\n" +
                "            if (emailInput && passwordInput) {\n" +
                "                // Autofill if empty and not already auto-submitted in this login view\n" +
                "                if (!emailInput.value && !passwordInput.value && !window.__autoSubmitted) {\n" +
                "                    var email = AndroidApp.getSavedEmail();\n" +
                "                    var password = AndroidApp.getSavedPassword();\n" +
                "                    if (email && password) {\n" +
                "                        window.__autoSubmitted = true;\n" +
                "                        emailInput.value = email;\n" +
                "                        emailInput.dispatchEvent(new Event('input', { bubbles: true }));\n" +
                "                        passwordInput.value = password;\n" +
                "                        passwordInput.dispatchEvent(new Event('input', { bubbles: true }));\n" +
                "                        setTimeout(function() {\n" +
                "                            var submitBtn = document.querySelector('button[type=\"submit\"]');\n" +
                "                            if (submitBtn) {\n" +
                "                                submitBtn.click();\n" +
                "                            }\n" +
                "                        }, 500);\n" +
                "                    }\n" +
                "                }\n" +
                "            } else {\n" +
                "                // Reset auto-submitted flag when login inputs are not visible\n" +
                "                window.__autoSubmitted = false;\n" +
                "            }\n" +
                "        }, 1000);\n" +
                "    }\n" +
                "\n" +
                "    // Intercept form submit to save the latest credentials\n" +
                "    if (!window.__submitListenerAttached) {\n" +
                "        window.__submitListenerAttached = true;\n" +
                "        document.addEventListener('submit', function(event) {\n" +
                "            var emailInput = document.querySelector('input[type=\"email\"]');\n" +
                "            var passwordInput = document.querySelector('input[type=\"password\"]');\n" +
                "            if (emailInput && passwordInput && emailInput.value && passwordInput.value) {\n" +
                "                AndroidApp.saveCredentials(emailInput.value, passwordInput.value);\n" +
                "            }\n" +
                "        });\n" +
                "    }\n" +
                "})();";
        webView.evaluateJavascript(js, null);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private void applyLockdownWindowMode(boolean enabled) {
        Window window = getWindow();
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            );
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    private static class ErpJavaScriptInterface {
        private final Context context;

        ErpJavaScriptInterface(Context context) {
            this.context = context;
        }

        @JavascriptInterface
        public String getSavedEmail() {
            return AppConfig.erpEmail(context);
        }

        @JavascriptInterface
        public String getSavedPassword() {
            return AppConfig.erpPassword(context);
        }

        @JavascriptInterface
        public void saveCredentials(String email, String password) {
            AppConfig.setErpEmail(context, email);
            AppConfig.setErpPassword(context, password);
        }
    }
}
