package ru.mirea.surveys.android.util;

import android.content.ContentResolver;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;

public final class CsvFiles {
    private static final int LIMIT = 5 * 1024 * 1024;

    private CsvFiles() {}

    public static MultipartBody.Part read(ContentResolver resolver, Uri uri) throws IOException {
        try (InputStream input = resolver.openInputStream(uri);
                ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("Не удалось открыть выбранный файл.");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (data.size() + count > LIMIT) throw new IOException("CSV должен быть не больше 5 МБ.");
                data.write(buffer, 0, count);
            }
            if (data.size() == 0) throw new IOException("Выбран пустой CSV.");
            RequestBody body = RequestBody.create(data.toByteArray(), MediaType.get("text/csv"));
            return MultipartBody.Part.createFormData("file", "surveys.csv", body);
        }
    }

    public static void write(ContentResolver resolver, Uri uri, ResponseBody body) throws IOException {
        try (ResponseBody response = body; OutputStream output = resolver.openOutputStream(uri, "wt")) {
            if (output == null) throw new IOException("Не удалось открыть файл для записи.");
            InputStream input = response.byteStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        }
    }
}
