package ru.mirea.surveys.android.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;

import ru.mirea.surveys.android.R;
import ru.mirea.surveys.android.model.SurveyModels.User;
import ru.mirea.surveys.android.util.SurveyRules;

public final class LoginActivity extends ScreenActivity {
    private EditText email;
    private EditText password;
    private TextView message;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_login);
        applyInsets(findViewById(R.id.login_root));
        email = findViewById(R.id.email);
        password = findViewById(R.id.password);
        message = findViewById(R.id.login_message);
        progress = findViewById(R.id.progress);
        findViewById(R.id.login).setOnClickListener(v -> login());
        password.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            login();
            return true;
        });
        run(client::restore, restored -> {
            if (restored) enter(client.user());
        }, message::setText);
    }

    private void login() {
        if (busy) return;
        if (client.user() != null) {
            enter(client.user());
            return;
        }
        String address = email.getText().toString().trim();
        String entered = password.getText().toString();
        if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
            email.setError("Введите действительный адрес.");
            return;
        }
        if (entered.trim().isEmpty() || entered.length() > 128) {
            password.setError("Введите пароль длиной до 128 символов.");
            return;
        }
        message.setText("");
        run(() -> client.login(address, entered), this::enter, message::setText);
    }

    private void enter(User user) {
        if (user == null) return;
        password.setText("");
        if (user.passwordChangeRequired()) {
            replaceTemporaryPassword(user);
            return;
        }
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private void replaceTemporaryPassword(User user) {
        EditText replacement = new EditText(this);
        replacement.setHint("Новый пароль");
        replacement.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        replacement.setSaveEnabled(false);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Смена временного пароля")
                .setMessage("Для входа задайте постоянный пароль.")
                .setView(replacement)
                .setCancelable(false)
                .setNegativeButton("Выйти", (d, v) ->
                        run(() -> { client.logout(); return null; }, ignored -> {}, message::setText))
                .setPositiveButton("Сменить", null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String entered = replacement.getText().toString();
            String error = SurveyRules.passwordError(entered, user.email());
            if (error != null) {
                replacement.setError(error);
                return;
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            run(() -> { client.changePassword(null, entered, true); return client.user(); }, updated -> {
                dialog.dismiss();
                enter(updated);
            }, failure -> {
                if (client.user() == null) {
                    dialog.dismiss();
                    message.setText(failure);
                } else {
                    replacement.setError(failure);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                }
            });
        });
    }
}
