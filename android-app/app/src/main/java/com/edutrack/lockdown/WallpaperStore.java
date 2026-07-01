package com.edutrack.lockdown;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class WallpaperStore {
    private static final String FILE_NAME = "lockdown_wallpaper.img";
    private static final String URL_FILE_NAME = "lockdown_wallpaper.url";

    private WallpaperStore() {
    }

    static Drawable load(Context context) {
        File file = imageFile(context);
        if (!file.exists()) return null;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
        if (bitmap == null) return null;
        return new BitmapDrawable(context.getResources(), bitmap);
    }

    static void ensureDownloaded(Context context) {
        String wallpaperUrl = AppConfig.lockdownWallpaperUrl(context);
        if (wallpaperUrl.isEmpty()) {
            imageFile(context).delete();
            urlFile(context).delete();
            return;
        }
        if (wallpaperUrl.equals(readLastUrl(context)) && imageFile(context).exists()) return;
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(wallpaperUrl).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.connect();
            if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) return;
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(imageFile(context))) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
            }
            writeLastUrl(context, wallpaperUrl);
        } catch (Exception ignored) {
        }
    }

    private static File imageFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    private static File urlFile(Context context) {
        return new File(context.getFilesDir(), URL_FILE_NAME);
    }

    private static String readLastUrl(Context context) {
        try (InputStream input = context.openFileInput(URL_FILE_NAME)) {
            byte[] data = input.readAllBytes();
            return new String(data);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static void writeLastUrl(Context context, String wallpaperUrl) {
        try (FileOutputStream output = context.openFileOutput(URL_FILE_NAME, Context.MODE_PRIVATE)) {
            output.write(wallpaperUrl.getBytes());
        } catch (Exception ignored) {
        }
    }
}
