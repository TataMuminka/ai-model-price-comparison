package pl.rozmowa.cenymodeli;

import android.text.Html;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pobiera i normalizuje cenniki providerow do wspolnego schematu JSON.
 * Uzywane przez aplikacje Android do lokalnej aktualizacji danych.
 */
public final class Updater {
    private static final String TAG = "CenyModeliAI";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36";

    private static final Pattern UNLID_ROW = Pattern.compile("<tr id=\"([^\"]+)\"([^>]*)>", Pattern.DOTALL);
    private static final Pattern UNLID_ATTR =
            Pattern.compile("data-(name|in|out|cached|ctx|max|ok|rel)=\"([^\"]*)\"");
    private static final Pattern UNLID_TITLE =
            Pattern.compile("<a class=\"tname\"[^>]*>(.*?)</a>", Pattern.DOTALL);

    private Updater() {
    }

    public static JSONObject fetchAll() throws Exception {
        return fetchAll("");
    }

    public static JSONObject fetchAll(String unlidKey) throws Exception {
        JSONArray rows = new JSONArray();
        JSONObject errors = new JSONObject();

        runProvider("Venice", rows, errors, () -> addVenice(rows));
        runProvider("OpenRouter", rows, errors, () -> addOpenRouter(rows));
        runProvider("Unlid", rows, errors, () -> addUnlid(rows, unlidKey));
        runProvider("DeepInfra", rows, errors, () -> addDeepInfra(rows));
        runProvider("nanoGPT", rows, errors, () -> addNanoGpt(rows));

        JSONObject counts = new JSONObject();
        JSONArray providers = new JSONArray();
        String[] order = {"Venice", "OpenRouter", "Unlid", "DeepInfra", "nanoGPT"};
        for (String provider : order) {
            int count = 0;
            for (int i = 0; i < rows.length(); i++) {
                if (provider.equals(rows.getJSONObject(i).optString("provider"))) {
                    count++;
                }
            }
            counts.put(provider, count);
            providers.put(provider);
        }

        JSONObject payload = new JSONObject();
        payload.put("schemaVersion", 1);
        payload.put("generated", isoNow());
        payload.put("providers", providers);
        payload.put("counts", counts);
        payload.put("rows", rows);
        payload.put("errors", errors);
        return payload;
    }

    private static void runProvider(String name, JSONArray rows, JSONObject errors, ProviderCall call) {
        int before = rows.length();
        try {
            call.run();
            if (rows.length() == before) {
                errors.put(name, "0 modeli");
                Log.w(TAG, "Provider " + name + " returned no models");
            }
        } catch (Exception exc) {
            while (rows.length() > before) {
                rows.remove(rows.length() - 1);
            }
            try {
                errors.put(name, message(exc));
            } catch (Exception ignored) {
                // JSONObject.put nie powinien rzucic dla String.
            }
            Log.w(TAG, "Provider " + name + " failed", exc);
        }
    }

    private static String message(Exception exc) {
        String text = exc.getMessage();
        return text == null || text.isEmpty() ? exc.getClass().getSimpleName() : text;
    }

    private interface ProviderCall {
        void run() throws Exception;
    }

    private static void addVenice(JSONArray rows) throws Exception {
        JSONObject root = fetchJson("https://api.venice.ai/api/v1/models");
        JSONArray data = root.optJSONArray("data");
        if (data == null) {
            return;
        }
        for (int i = 0; i < data.length(); i++) {
            JSONObject model = data.optJSONObject(i);
            if (model == null || !"text".equals(model.optString("type"))) {
                continue;
            }
            JSONObject spec = model.optJSONObject("model_spec");
            if (spec == null) {
                continue;
            }
            JSONObject pricing = spec.optJSONObject("pricing");
            if (pricing == null) {
                continue;
            }
            String id = model.optString("id", "");
            String name = spec.optString("name", id);
            Double input = usd(pricing, "input");
            Double output = usd(pricing, "output");
            Double cached = usd(pricing, "cache_input");
            Long context = spec.has("availableContextTokens")
                    ? spec.optLong("availableContextTokens")
                    : model.optLong("context_length");
            addRow(rows, "Venice", name, id, input, output, cached, context,
                    "https://venice.ai/chat?model=" + id,
                    model.optBoolean("offline") ? "offline" : "live");
        }
    }

    private static Double usd(JSONObject pricing, String key) {
        JSONObject node = pricing.optJSONObject(key);
        if (node == null || !node.has("usd") || node.isNull("usd")) {
            return null;
        }
        double value = node.optDouble("usd", Double.NaN);
        return Double.isNaN(value) ? null : value;
    }

    private static void addOpenRouter(JSONArray rows) throws Exception {
        JSONObject root = fetchJson("https://openrouter.ai/api/v1/models");
        JSONArray data = root.optJSONArray("data");
        if (data == null) {
            return;
        }
        for (int i = 0; i < data.length(); i++) {
            JSONObject model = data.optJSONObject(i);
            if (model == null) {
                continue;
            }
            JSONObject pricing = model.optJSONObject("pricing");
            if (pricing == null) {
                continue;
            }
            String id = model.optString("id", "");
            String name = model.optString("name", id);
            Double input = perMillion(pricing, "prompt");
            Double output = perMillion(pricing, "completion");
            Double cached = perMillion(pricing, "input_cache_read");
            Long context = model.has("context_length") ? model.optLong("context_length") : null;
            addRow(rows, "OpenRouter", name, id, input, output, cached, context,
                    "https://openrouter.ai/" + id, "live");
        }
    }

    private static Double perMillion(JSONObject pricing, String key) {
        if (!pricing.has(key) || pricing.isNull(key)) {
            return null;
        }
        double value = pricing.optDouble(key, Double.NaN);
        return Double.isNaN(value) ? null : value * 1_000_000.0;
    }

    private static void addDeepInfra(JSONArray rows) throws Exception {
        JSONObject root = fetchJson("https://api.deepinfra.com/v1/models");
        JSONArray data = root.optJSONArray("data");
        if (data == null) {
            return;
        }
        for (int i = 0; i < data.length(); i++) {
            JSONObject model = data.optJSONObject(i);
            if (model == null) {
                continue;
            }
            JSONObject metadata = model.optJSONObject("metadata");
            if (metadata == null) {
                continue;
            }
            JSONObject pricing = metadata.optJSONObject("pricing");
            if (pricing == null || !pricing.has("input_tokens") || !pricing.has("output_tokens")) {
                continue;
            }
            String id = model.optString("id", "");
            String name = id.contains("/") ? id.substring(id.lastIndexOf('/') + 1) : id;
            Double input = pricing.isNull("input_tokens") ? null : pricing.optDouble("input_tokens");
            Double output = pricing.isNull("output_tokens") ? null : pricing.optDouble("output_tokens");
            Double cached = pricing.has("cache_read_tokens") && !pricing.isNull("cache_read_tokens")
                    ? pricing.optDouble("cache_read_tokens") : null;
            Long context = metadata.has("context_length") ? metadata.optLong("context_length") : null;
            addRow(rows, "DeepInfra", name, id, input, output, cached, context,
                    "https://deepinfra.com/" + id, "live");
        }
    }

    private static void addNanoGpt(JSONArray rows) throws Exception {
        JSONObject root = fetchJson("https://nano-gpt.com/api/models");
        JSONObject models = root.optJSONObject("models");
        if (models == null) {
            return;
        }
        JSONObject text = models.optJSONObject("text");
        if (text == null) {
            return;
        }
        Iterator<String> keys = text.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject model = text.optJSONObject(key);
            if (model == null || !model.optBoolean("visible", true)) {
                continue;
            }
            String id = model.optString("model", key);
            String name = model.optString("name", id);
            JSONObject pricing = model.optJSONObject("pricing");
            JSONObject effectiveRoot = model.optJSONObject("effective_pricing");
            JSONObject effective = effectiveRoot == null
                    ? null : effectiveRoot.optJSONObject("effective_price");
            Double input = optionalDouble(model, "input_price_per_million");
            Double output = optionalDouble(model, "output_price_per_million");
            if (input == null) {
                input = perMillionFromPerThousand(effective, "inputPer1kTokens");
            }
            if (output == null) {
                output = perMillionFromPerThousand(effective, "outputPer1kTokens");
            }
            Double cached = perMillionFromPerThousand(pricing, "cacheReadInputPer1kTokens");
            if (cached == null) {
                cached = perMillionFromPerThousand(effective, "cacheReadInputPer1kTokens");
            }
            Long context = null;
            long maxInput = model.optLong("maxInputTokens", 0L);
            long maxOutput = model.optLong("maxOutputTokens", 0L);
            if (maxInput > 0L) {
                context = maxInput;
            } else if (maxOutput > 0L) {
                context = maxOutput;
            }
            addRow(rows, "nanoGPT", name, id, input, output, cached, context,
                    "https://nano-gpt.com/models/text/" + id, "live");
        }
    }

    private static Double optionalDouble(JSONObject object, String key) {
        if (object == null || !object.has(key) || object.isNull(key)) {
            return null;
        }
        double value = object.optDouble(key, Double.NaN);
        return Double.isNaN(value) ? null : value;
    }

    private static Double perMillionFromPerThousand(JSONObject object, String key) {
        Double value = optionalDouble(object, key);
        return value == null ? null : value * 1000.0;
    }

    private static void addUnlid(JSONArray rows, String apiKey) throws Exception {
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            int before = rows.length();
            try {
                addUnlidApi(rows, apiKey.trim());
                if (rows.length() > before) {
                    return;
                }
            } catch (Exception exc) {
                Log.w(TAG, "Unlid API failed, falling back to scrape", exc);
            }
            while (rows.length() > before) {
                rows.remove(rows.length() - 1);
            }
        }
        addUnlidScrape(rows);
    }

    private static void addUnlidApi(JSONArray rows, String apiKey) throws Exception {
        JSONObject root = fetchJson("https://api.unlid.ai/v1/models", apiKey);
        JSONArray data = root.optJSONArray("data");
        if (data == null) {
            throw new IOException("Brak listy modeli Unlid");
        }
        for (int i = 0; i < data.length(); i++) {
            JSONObject model = data.optJSONObject(i);
            if (model == null) {
                continue;
            }
            String id = model.optString("id", "");
            JSONObject meta = model.optJSONObject("unlid");
            if (meta == null) {
                meta = new JSONObject();
            }
            JSONObject pricing = meta.optJSONObject("pricing");
            if (pricing == null) {
                pricing = model.optJSONObject("pricing");
            }
            Double input = firstDouble(pricing, "input_usd_per_m", "input", "input_per_m");
            Double output = firstDouble(pricing, "output_usd_per_m", "output", "output_per_m");
            Double cached = firstDouble(pricing, "cached_input_usd_per_m", "cache_read_usd_per_m", "cached");
            Long context = meta.has("context_length")
                    ? meta.optLong("context_length")
                    : (model.has("context_length") ? model.optLong("context_length") : null);
            String status = meta.optString("status", "live");
            if (meta.has("available") && !meta.optBoolean("available", true)) {
                status = "paused";
            }
            String name = meta.optString("name", id);
            addRow(rows, "Unlid", name, id, input, output, cached, context,
                    "https://unlid.ai/models/" + id, status);
        }
    }

    private static Double firstDouble(JSONObject object, String... keys) {
        if (object == null) {
            return null;
        }
        for (String key : keys) {
            if (object.has(key) && !object.isNull(key)) {
                double value = object.optDouble(key, Double.NaN);
                if (!Double.isNaN(value)) {
                    return value;
                }
            }
        }
        return null;
    }

    private static void addUnlidScrape(JSONArray rows) throws Exception {
        String page = fetchText("https://unlid.ai/models");
        Matcher rowMatcher = UNLID_ROW.matcher(page);
        while (rowMatcher.find()) {
            String id = rowMatcher.group(1);
            String attrsText = rowMatcher.group(2);
            Map<String, String> attrs = new HashMap<>();
            Matcher attrMatcher = UNLID_ATTR.matcher(attrsText);
            while (attrMatcher.find()) {
                attrs.put(attrMatcher.group(1), attrMatcher.group(2));
            }
            int end = page.indexOf("</tr>", rowMatcher.end());
            String block = end == -1 ? "" : page.substring(rowMatcher.start(), end);
            Matcher titleMatcher = UNLID_TITLE.matcher(block);
            String name = attrs.containsKey("name") ? attrs.get("name") : id;
            if (titleMatcher.find()) {
                name = Html.fromHtml(titleMatcher.group(1), Html.FROM_HTML_MODE_LEGACY).toString().trim();
            }
            Double input = parseDouble(attrs.get("in"));
            Double output = parseDouble(attrs.get("out"));
            Double cached = parseDouble(attrs.get("cached"));
            Long context = parseLong(attrs.get("ctx"));
            String status = attrs.get("ok") == null || attrs.get("ok").isEmpty() ? "paused" : "live";
            addRow(rows, "Unlid", name, id, input, output, cached, context,
                    "https://unlid.ai/models/" + id, status);
        }
    }

    private static Double parseDouble(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException exc) {
            return null;
        }
    }

    private static Long parseLong(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exc) {
            return null;
        }
    }

    private static void addRow(JSONArray rows, String provider, String name, String id,
                               Double input, Double output, Double cached, Long context,
                               String url, String status) throws Exception {
        JSONObject row = new JSONObject();
        row.put("provider", provider);
        row.put("name", name);
        row.put("id", id);
        row.put("input", input == null ? JSONObject.NULL : input);
        row.put("output", output == null ? JSONObject.NULL : output);
        row.put("cached", cached == null ? JSONObject.NULL : cached);
        row.put("context", context == null ? JSONObject.NULL : context);
        row.put("url", url);
        row.put("status", status);
        rows.put(row);
    }

    private static JSONObject fetchJson(String url) throws Exception {
        return fetchJson(url, null);
    }

    private static JSONObject fetchJson(String url, String bearer) throws Exception {
        return new JSONObject(fetchText(url, bearer));
    }

    private static String fetchText(String url) throws IOException {
        return fetchText(url, null);
    }

    private static String fetchText(String url, String bearer) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return fetchTextOnce(url, bearer);
            } catch (IOException exc) {
                last = exc;
                if (attempt < 2) {
                    try {
                        Thread.sleep(1000L << attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Przerwano pobieranie", interrupted);
                    }
                }
            }
        }
        throw last == null ? new IOException("Nieznany błąd pobierania") : last;
    }

    private static String fetchTextOnce(String url, String bearer) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(30_000);
            connection.setReadTimeout(30_000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "*/*");
            if (bearer != null && !bearer.isEmpty()) {
                connection.setRequestProperty("Authorization", "Bearer " + bearer);
            }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " dla " + url);
            }
            InputStream stream = connection.getInputStream();
            StringBuilder builder = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                char[] buffer = new char[8192];
                int read;
                while ((read = reader.read(buffer)) != -1) {
                    builder.append(buffer, 0, read);
                }
            }
            return builder.toString();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String isoNow() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }
}
