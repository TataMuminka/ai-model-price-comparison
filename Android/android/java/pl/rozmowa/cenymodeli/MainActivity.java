package pl.rozmowa.cenymodeli;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String TAG = "CenyModeliAI";
    private static final long MAX_CACHE_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final int WEEKLY_JOB_ID = 4101;
    private static final String[] REQUIRED_PROVIDERS =
            {"Venice", "OpenRouter", "Unlid", "DeepInfra", "nanoGPT"};

    private WebView webView;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean pageLoaded = false;
    private volatile boolean autoChecked = false;
    private volatile boolean refreshing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLogger.install(this);

        try {
            applySystemBars();
        } catch (Throwable exc) {
            Log.w(TAG, "Nie można ustawić pasków systemowych", exc);
        }
        try {
            scheduleWeeklyUpdate();
        } catch (Throwable exc) {
            Log.w(TAG, "Nie można zaplanować aktualizacji tygodniowej", exc);
        }

        webView = new WebView(this);
        webView.setBackgroundColor(Color.WHITE);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);

        webView.addJavascriptInterface(new AppBridge(), "AppBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if (scheme != null && (scheme.equals("http") || scheme.equals("https"))) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                loadCachedData();
                injectState();
                injectSettingsState();
                if (!autoChecked) {
                    autoChecked = true;
                    maybeAutoRefresh();
                }
            }
        });

        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");

        String crash = CrashLogger.take(this);
        if (!crash.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.crash_title)
                    .setMessage(crash.length() > 3000 ? crash.substring(0, 3000) : crash)
                    .setPositiveButton(R.string.ok, null)
                    .show();
        }
    }

    private void applySystemBars() {
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        applySystemBars(mode == Configuration.UI_MODE_NIGHT_YES);
    }

    private void applySystemBars(boolean dark) {
        if (Build.VERSION.SDK_INT < 23) {
            return;
        }
        getWindow().setStatusBarColor(Color.parseColor(dark ? "#0D1117" : "#F4F6FA"));
        getWindow().setNavigationBarColor(Color.parseColor(dark ? "#161B22" : "#FFFFFF"));
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private final class AppBridge {
        @JavascriptInterface
        public void refresh() {
            runOnUiThread(() -> refreshData(true));
        }

        @JavascriptInterface
        public void openSettings() {
            runOnUiThread(MainActivity.this::showSettingsDialog);
        }

        @JavascriptInterface
        public void setDarkMode(boolean dark) {
            runOnUiThread(() -> applySystemBars(dark));
        }

        @JavascriptInterface
        public void saveAlert(String json) {
            runOnUiThread(() -> {
                try {
                    PriceStateStore.saveAlert(MainActivity.this, new JSONObject(json));
                    injectState();
                } catch (Exception exc) {
                    Toast.makeText(MainActivity.this, R.string.alert_save_failed,
                            Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public void deleteAlert(String provider, String id, String metric) {
            runOnUiThread(() -> {
                try {
                    PriceStateStore.deleteAlert(MainActivity.this, provider, id, metric);
                    injectState();
                } catch (Exception ignored) {
                    // Brak zmian.
                }
            });
        }

        @JavascriptInterface
        public void clearTriggered() {
            runOnUiThread(() -> {
                try {
                    PriceStateStore.clearTriggered(MainActivity.this);
                    injectState();
                } catch (Exception ignored) {
                    // Brak zmian.
                }
            });
        }

        @JavascriptInterface
        public boolean hasUnlidKey() {
            return SecureKeyStore.hasKey(MainActivity.this);
        }

        @JavascriptInterface
        public void saveUnlidKey(String value) {
            runOnUiThread(() -> {
                SecureKeyStore.save(MainActivity.this, value);
                injectSettingsState();
                refreshData(true);
            });
        }

        @JavascriptInterface
        public void clearUnlidKey() {
            runOnUiThread(() -> {
                SecureKeyStore.clear(MainActivity.this);
                injectSettingsState();
                refreshData(true);
            });
        }
    }

    private void showSettingsDialog() {
        boolean hasKey = SecureKeyStore.hasKey(this);

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hasKey ? R.string.unlid_hint_replace : R.string.unlid_hint_new);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        String message = getString(hasKey
                ? R.string.unlid_message_has_key
                : R.string.unlid_message_no_key);

        new AlertDialog.Builder(this)
                .setTitle(R.string.unlid_title)
                .setMessage(message)
                .setView(input)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (value.isEmpty()) {
                        Toast.makeText(this, hasKey ? R.string.key_unchanged : R.string.key_empty,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    SecureKeyStore.save(this, value);
                    refreshData(true);
                })
                .setNeutralButton(R.string.delete, (dialog, which) -> {
                    SecureKeyStore.clear(this);
                    refreshData(true);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void loadCachedData() {
        JSONObject cached = PriceRepository.read(this);
        if (cached != null && cached.optJSONArray("rows") != null) {
            injectData(cached.toString());
        }
    }

    private void maybeAutoRefresh() {
        JSONObject cached = PriceRepository.read(this);
        if (cached == null) {
            refreshData(false);
            return;
        }
        if (!hasAllProviders(cached)) {
            refreshData(false);
            return;
        }
        String generated = cached.optString("generated", "");
        long timestamp = parseTimestamp(generated);
        if (timestamp == 0 || System.currentTimeMillis() - timestamp > MAX_CACHE_AGE_MS) {
            refreshData(false);
        }
    }

    private boolean hasAllProviders(JSONObject cached) {
        org.json.JSONArray providers = cached.optJSONArray("providers");
        if (providers == null) {
            return false;
        }
        for (String required : REQUIRED_PROVIDERS) {
            boolean found = false;
            for (int i = 0; i < providers.length(); i++) {
                if (required.equals(providers.optString(i))) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private void scheduleWeeklyUpdate() {
        ComponentName component = new ComponentName(this, UpdateJobService.class);
        JobInfo job = new JobInfo.Builder(WEEKLY_JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(7L * 24L * 60L * 60L * 1000L, 60L * 60L * 1000L)
                .setPersisted(true)
                .build();
        JobScheduler scheduler = (JobScheduler) getSystemService(JOB_SCHEDULER_SERVICE);
        if (scheduler != null) {
            scheduler.schedule(job);
        }
    }

    private long parseTimestamp(String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        // Python zapisuje czas jako ISO z "+00:00", Java jako "Z" — oba w UTC.
        String normalized = value.endsWith("+00:00")
                ? value.substring(0, value.length() - 6) + "Z"
                : value;
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date date = format.parse(normalized);
            return date == null ? 0 : date.getTime();
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void refreshData(boolean userInitiated) {
        if (refreshing) {
            return;
        }
        refreshing = true;
        if (userInitiated) {
            setStatus("fetching", false);
        }

        executor.execute(() -> {
            try {
                JSONObject data = PriceRepository.refresh(this);
                PriceStateStore.record(this, data);
                int total = data.optJSONArray("rows") == null ? 0 : data.optJSONArray("rows").length();
                JSONObject errors = data.optJSONObject("errors");
                String errorSummary = summarizeErrors(errors);
                boolean totalFailure = errors != null
                        && errors.length() >= REQUIRED_PROVIDERS.length;
                runOnUiThread(() -> {
                    injectData(data.toString());
                    injectState();
                    injectSettingsState();
                    if (errorSummary.isEmpty()) {
                        setStatus("updated", statusParams("total", total), false);
                    } else if (totalFailure) {
                        setStatus("failed", statusParams("list", errorSummary), true);
                    } else {
                        setStatus("partial", statusParams("total", total, "list", errorSummary), false);
                    }
                    refreshing = false;
                });
            } catch (Throwable exc) {
                Log.e(TAG, "Aktualizacja nie powiodła się", exc);
                runOnUiThread(() -> {
                    setStatus("error_generic", true);
                    refreshing = false;
                });
            }
        });
    }

    private String summarizeErrors(JSONObject errors) {
        if (errors == null || errors.length() == 0) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        Iterator<String> keys = errors.keys();
        while (keys.hasNext()) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(keys.next());
        }
        return builder.toString();
    }

    private void injectData(String json) {
        if (!pageLoaded) {
            return;
        }
        String safe = json.replace("</", "<\\/");
        webView.evaluateJavascript("window.setPriceData(" + safe + ");", null);
    }

    private void injectState() {
        if (!pageLoaded) {
            return;
        }
        String safe = PriceStateStore.load(this).toString().replace("</", "<\\/");
        webView.evaluateJavascript("window.setAppState(" + safe + ");", null);
    }

    private void injectSettingsState() {
        if (!pageLoaded) {
            return;
        }
        webView.evaluateJavascript(
                "window.setSettingsState({hasKey:" + SecureKeyStore.hasKey(this)
                        + ",version:" + JSONObject.quote(appVersion()) + "});",
                null);
    }

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception exc) {
            Log.w(TAG, "Nie można odczytać wersji aplikacji", exc);
            return "?";
        }
    }

    private void setStatus(String code, boolean error) {
        setStatus(code, null, error);
    }

    private static JSONObject statusParams(Object... pairs) {
        JSONObject params = new JSONObject();
        try {
            for (int i = 0; i + 1 < pairs.length; i += 2) {
                params.put(String.valueOf(pairs[i]), pairs[i + 1]);
            }
        } catch (JSONException ignored) {
            // Klucze i wartosci sa stale, blad nie powinien wystapic.
        }
        return params;
    }

    private void setStatus(String code, JSONObject params, boolean error) {
        if (!pageLoaded) {
            return;
        }
        // Kod komunikatu jest tlumaczony w warstwie HTML (wybor jezyka w UI).
        JSONObject payload = new JSONObject();
        try {
            payload.put("code", code);
            if (params != null) {
                payload.put("params", params);
            }
        } catch (JSONException ignored) {
            // Jak wyzej: klucze sa stale.
        }
        webView.evaluateJavascript(
                "window.setUpdateStatus(" + payload + ", " + error + ");",
                null);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
