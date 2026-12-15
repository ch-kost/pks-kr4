package ru.mirea.surveys.android.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import ru.mirea.surveys.android.net.ApiFailure;
import ru.mirea.surveys.android.net.SurveyClient;

abstract class ScreenActivity extends AppCompatActivity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    SurveyClient client;
    ProgressBar progress;
    boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        client = SurveyClient.get(this);
    }

    void applyInsets(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets area = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(area.left, area.top, area.right, area.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    interface Work<T> {
        T run() throws IOException;
    }

    <T> void run(Work<T> task, Consumer<T> success, Consumer<String> failure) {
        if (busy) return;
        busy = true;
        progress.setVisibility(View.VISIBLE);
        worker.submit(() -> {
            T result = null;
            String error = null;
            try {
                result = task.run();
            } catch (ApiFailure issue) {
                error = issue.getMessage();
            } catch (ConnectException | SocketTimeoutException issue) {
                error = "Сервер опросов недоступен. Проверьте запуск КР №3.";
            } catch (IOException issue) {
                error = "Сетевая ошибка или не удалось прочитать файл.";
            } catch (RuntimeException issue) {
                error = "Не удалось обработать ответ сервера.";
            }
            T value = result;
            String message = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                busy = false;
                progress.setVisibility(this instanceof LoginActivity ? View.GONE : View.INVISIBLE);
                if (message == null) success.accept(value); else failure.accept(message);
            });
        });
    }

    void goToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
