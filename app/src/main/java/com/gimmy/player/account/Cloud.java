package com.gimmy.player.account;

import androidx.annotation.VisibleForTesting;
import com.gimmy.player.BuildConfig;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;
import org.json.JSONObject;

/** The Supabase project this build belongs to. A build without one has no accounts and stays on the device. */
public final class Cloud {
    private static volatile String url = BuildConfig.SUPABASE_URL;
    private static volatile String key = BuildConfig.SUPABASE_KEY;

    private Cloud() {}

    public static boolean configured() {
        return !url.isEmpty();
    }

    @VisibleForTesting public static void use(String projectUrl, String publishableKey) {
        url = projectUrl;
        key = publishableKey;
    }

    static String url() {
        return url;
    }

    /** Calls a database function as the signed-in account. */
    public static String function(String name, String token, JSONObject arguments) throws CloudException {
        return call("POST", "/rest/v1/rpc/" + name, token, arguments);
    }

    /** Sends one request and returns the response text. The key names the app; the token names the account. */
    static String call(String method, String path, String token, JSONObject body) throws CloudException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url + path).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("apikey", key);
            connection.setRequestProperty("Accept", "application/json");
            if (token != null) connection.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                byte[] content = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(content.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(content);
                }
            }
            int status = connection.getResponseCode();
            boolean ok = status >= 200 && status < 300;
            String text = read(ok ? connection.getInputStream() : connection.getErrorStream());
            if (!ok) throw rejected(status, text);
            return text;
        } catch (IOException unreachable) {
            throw new CloudException(CloudException.OFFLINE, 0, unreachable);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (stream) {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int count; (count = stream.read(buffer)) != -1; ) result.write(buffer, 0, count);
            return new String(result.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static CloudException rejected(int status, String text) {
        String code = "";
        try {
            JSONObject error = new JSONObject(text);
            // Auth sends its reason as error_code. The database and older auth replies use code or error.
            for (String field : new String[]{"error_code", "code", "error"}) {
                if (code.isEmpty() && error.opt(field) instanceof String reason) code = reason;
            }
        } catch (JSONException notJson) {
            // A paused project or a proxy can answer with a web page.
        }
        return new CloudException(code, status, null);
    }
}
