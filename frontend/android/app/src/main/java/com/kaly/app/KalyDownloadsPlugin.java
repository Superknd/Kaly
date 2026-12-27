package com.kaly.app;

import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.IOException;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@CapacitorPlugin(name = "KalyDownloads")
public class KalyDownloadsPlugin extends Plugin {
    private final Map<String, Uri> pendingDownloads = new HashMap<>();

    @PluginMethod
    public synchronized void beginSave(PluginCall call) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            call.reject("L'enregistrement dans Telechargements/Kaly necessite Android 10 ou ulterieur.");
            return;
        }

        String name = call.getString("name");
        if (name == null || name.trim().isEmpty()) {
            call.reject("Le nom du fichier à télécharger est manquant.");
            return;
        }
        name = name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (name.length() > 255) name = name.substring(0, 255);

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE,
                call.getString("mimeType", "application/octet-stream"));
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/Kaly");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri uri;
        try {
            uri = getContext().getContentResolver().insert(
                    Uri.parse("content://media/external/downloads"), values);
        } catch (SecurityException | IllegalArgumentException | IllegalStateException error) {
            call.reject("Impossible de creer le fichier dans Telechargements/Kaly.", error);
            return;
        }
        if (uri == null) {
            call.reject("Impossible de creer le fichier dans Telechargements/Kaly.");
            return;
        }

        String id = UUID.randomUUID().toString();
        pendingDownloads.put(id, uri);
        JSObject result = new JSObject();
        result.put("id", id);
        call.resolve(result);
    }

    @PluginMethod
    public synchronized void writeChunk(PluginCall call) {
        String id = call.getString("id");
        String data = call.getString("data");
        Uri uri = id == null ? null : pendingDownloads.get(id);
        if (uri == null || data == null) {
            call.reject("Le fichier de téléchargement n’est plus disponible.");
            return;
        }

        try {
            byte[] bytes = Base64.decode(data, Base64.DEFAULT);
            if (bytes.length > 512 * 1024) {
                call.reject("Le bloc de téléchargement dépasse la taille autorisée.");
                return;
            }
            try (OutputStream output = getContext().getContentResolver().openOutputStream(uri, "wa")) {
                if (output == null) throw new IOException("Le fichier de destination est inaccessible.");
                output.write(bytes);
            }
            call.resolve();
        } catch (IllegalArgumentException | IOException | SecurityException error) {
            call.reject("Impossible d'ecrire le fichier dans Telechargements/Kaly.", error);
        }
    }

    @PluginMethod
    public synchronized void finishSave(PluginCall call) {
        String id = call.getString("id");
        Uri uri = id == null ? null : pendingDownloads.get(id);
        if (uri == null) {
            call.reject("Le fichier de téléchargement n’est plus disponible.");
            return;
        }

        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        int updated;
        try {
            updated = getContext().getContentResolver().update(uri, values, null, null);
        } catch (SecurityException | IllegalArgumentException | IllegalStateException error) {
            call.reject("Impossible de finaliser le fichier dans Telechargements/Kaly.", error);
            return;
        }
        if (updated == 0) {
            call.reject("Le fichier n'a pas pu etre finalise dans Telechargements/Kaly.");
            return;
        }
        pendingDownloads.remove(id);
        call.resolve();
    }

    @PluginMethod
    public synchronized void cancelSave(PluginCall call) {
        String id = call.getString("id");
        Uri uri = id == null ? null : pendingDownloads.remove(id);
        if (uri == null) {
            call.resolve();
            return;
        }
        try {
            getContext().getContentResolver().delete(uri, null, null);
            call.resolve();
        } catch (SecurityException | IllegalArgumentException | IllegalStateException error) {
            call.reject("Le fichier temporaire dans Telechargements/Kaly n'a pas pu etre supprime.", error);
        }
    }
}
