package com.droidwebcam;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.function.IntConsumer;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class UpdateRelease {
    private static final String REPOSITORY = "siarheisinelnikau/droid-webcam";
    private static final String DOWNLOADS = "https://github.com/" + REPOSITORY + "/releases/download/";
    private static final long MAX_APK = 64L * 1024 * 1024;
    private final String tag;
    private final String name;
    private final String digest;
    private final long size;

    private UpdateRelease(String tag, String name, String digest, long size) {
        this.tag = tag;
        this.name = name;
        this.digest = digest;
        this.size = size;
    }

    String version() {
        return tag.substring(1);
    }

    static UpdateRelease check(String installed) throws IOException, JSONException {
        URL url = new URL("https://api.github.com/repos/" + REPOSITORY + "/releases?per_page=30");
        HttpsURLConnection request = connect(url);
        try (InputStream input = request.getInputStream()) {
            ByteArrayOutputStream json = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1; ) {
                if (json.size() + count > 2 * 1024 * 1024) throw new IOException("Release metadata is too large.");
                json.write(buffer, 0, count);
            }
            return select(new JSONArray(new String(json.toByteArray(), StandardCharsets.UTF_8)), installed);
        } finally {
            request.disconnect();
        }
    }

    static UpdateRelease select(JSONArray releases, String installed) throws IOException, JSONException {
        String latest = installed;
        UpdateRelease selected = null;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.getJSONObject(i);
            String tag = release.optString("tag_name");
            if (release.optBoolean("draft") || !tag.matches("v[0-9]{1,9}\\.[0-9]{1,9}\\.[0-9]{1,9}")) continue;
            String version = tag.substring(1);
            if (compareVersions(version, latest) <= 0) continue;
            String name = "DroidWebcam-" + version + "-android.apk";
            JSONArray assets = release.getJSONArray("assets");
            for (int index = 0; index < assets.length(); index++) {
                JSONObject asset = assets.getJSONObject(index);
                if (!name.equals(asset.optString("name")) || !"uploaded".equals(asset.optString("state"))) continue;
                long size = asset.optLong("size");
                String digest = asset.optString("digest");
                if (!digest.matches("sha256:[0-9a-fA-F]{64}") || size <= 0 || size > MAX_APK) {
                    throw new IOException("The release has no verifiable Android download.");
                }
                latest = version;
                selected = new UpdateRelease(tag, name, digest.substring(7).toLowerCase(Locale.ROOT), size);
                break;
            }
        }
        return selected;
    }

    private static int compareVersions(String left, String right) {
        String[] parts = left.split("\\.");
        String[] installed = right.split("\\.");
        for (int i = 0; i < parts.length; i++) {
            int order = Integer.compare(Integer.parseInt(parts[i]), Integer.parseInt(installed[i]));
            if (order != 0) return order;
        }
        return 0;
    }

    void download(File file, IntConsumer progress) throws IOException, NoSuchAlgorithmException {
        HttpsURLConnection request = connect(new URL(DOWNLOADS + tag + "/" + name));
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        try (DigestInputStream input = new DigestInputStream(request.getInputStream(), sha256);
                FileOutputStream output = new FileOutputStream(file)) {
            byte[] buffer = new byte[32768];
            long total = 0;
            int reported = -5;
            for (int count; (count = input.read(buffer)) != -1; ) {
                total += count;
                if (total > size) throw new IOException("The update exceeded its expected size.");
                output.write(buffer, 0, count);
                int percent = (int) (total * 100 / size);
                if (percent >= reported + 5 || percent == 100) {
                    progress.accept(percent);
                    reported = percent;
                }
            }
            StringBuilder hash = new StringBuilder(64);
            for (byte value : sha256.digest()) hash.append(String.format(Locale.ROOT, "%02x", value & 0xFF));
            if (total != size || !digest.contentEquals(hash)) throw new IOException("The update failed its integrity check.");
        } finally {
            request.disconnect();
        }
    }

    private static HttpsURLConnection connect(URL url) throws IOException {
        for (int redirects = 0; redirects < 5; redirects++) {
            String host = url.getHost();
            if (!"https".equals(url.getProtocol()) || !("api.github.com".equals(host) || "github.com".equals(host)
                    || "release-assets.githubusercontent.com".equals(host) || "objects.githubusercontent.com".equals(host))) {
                throw new IOException("GitHub redirected the update to an unexpected address.");
            }
            HttpsURLConnection request = (HttpsURLConnection) url.openConnection();
            request.setInstanceFollowRedirects(false);
            request.setConnectTimeout(8000);
            request.setReadTimeout(10000);
            request.setRequestProperty("User-Agent", "Droid-Webcam");
            if ("api.github.com".equals(host)) request.setRequestProperty("Accept", "application/vnd.github+json");
            int status;
            try {
                status = request.getResponseCode();
            } catch (IOException error) {
                request.disconnect();
                throw error;
            }
            if (status == 200) return request;
            String next = request.getHeaderField("Location");
            request.disconnect();
            if (status >= 300 && status < 400 && next != null) {
                url = new URL(url, next);
            } else {
                throw new IOException("GitHub returned HTTP " + status + ".");
            }
        }
        throw new IOException("GitHub redirected the update too many times.");
    }
}
