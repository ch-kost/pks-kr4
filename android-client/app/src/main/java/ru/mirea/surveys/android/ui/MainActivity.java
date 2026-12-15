package ru.mirea.surveys.android.ui;


import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;

import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.function.Consumer;
import ru.mirea.surveys.android.R;
import ru.mirea.surveys.android.model.SurveyModels.*;
import ru.mirea.surveys.android.net.ApiFailure;
import ru.mirea.surveys.android.net.SurveyApi;
import ru.mirea.surveys.android.util.SurveyRules;
import ru.mirea.surveys.android.util.UiText;

public final class MainActivity extends ScreenActivity {
    private MaterialToolbar toolbar;
    private FrameLayout content;
    private Runnable back;
    SurveyApi api;
    private SurveyScreens surveys;
    private AdminScreens admin;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        applyInsets(findViewById(R.id.main_root));
        toolbar = findViewById(R.id.toolbar);
        content = findViewById(R.id.content);
        progress = findViewById(R.id.progress);
        api = client.api();
        surveys = new SurveyScreens(this);
        admin = new AdminScreens(this);
        surveys.restoreFileState(state);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (busy) return;
                if (back == null) finish(); else back.run();
            }
        });
        menu();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        surveys.saveFileState(state);
        super.onSaveInstanceState(state);
    }

    void menu() {
        User user = client.user();
        if (user == null || user.passwordChangeRequired()) { goToLogin(); return; }
        LinearLayout body = scroll("Система опросов", null);
        heading(body, user.displayName());
        line(body, user.email() + "\n" + UiText.roles(user.roles()));
        button(body, "Аналитика", this::analytics);
        button(body, "Опросы", surveys::start);
        button(body, "Категории", admin::categories);
        if (user.admin()) {
            button(body, "Пользователи", () -> admin.users(0));
            button(body, "Журнал аудита", () -> admin.audit("", 0));
        }
        button(body, "Сменить пароль", this::changePassword);
        button(body, "Выйти", () -> confirm("Выйти из приложения?", "Выйти",
                () -> run(() -> { client.logout(); return null; }, ignored -> goToLogin(),
                        error -> goToLogin())));
    }

    private void analytics() {
        LinearLayout body = scroll("Аналитика", this::menu);
        button(body, "Обновить", this::analytics);
        request(api.analytics(), data -> {
            heading(body, "Сводка");
            line(body, "Всего опросов: " + data.total());
            line(body, "Активных (вне архива): " + data.active());
            line(body, "В архиве: " + data.archived());
            line(body, "Анонимных: " + data.anonymousCount());
            line(body, "Неанонимных: " + (data.active() - data.anonymousCount()));
            line(body, "Средняя целевая доля: " + UiText.percent(data.responseTarget()));
            group(body, "По категориям", data.byGroup(), value -> value);
            group(body, "По статусам", data.byStatus(), UiText::status);
            group(body, "По готовности", data.byReadiness(), UiText::readiness);
        });
    }

    private void group(LinearLayout body, String title, List<Count> values,
                       java.util.function.UnaryOperator<String> format) {
        heading(body, title);
        if (values.isEmpty()) line(body, "Нет данных");
        for (Count value : values) line(body, format.apply(value.name()) + " · " + value.count());
    }

    private void changePassword() {
        LinearLayout form = form();
        EditText current = field(form, "Текущий пароль", "", passwordInput(), 128);
        EditText replacement = field(form, "Новый пароль", "", passwordInput(), 128);
        dialog("Смена пароля", form, "Сменить", save -> {
            String before = current.getText().toString();
            String after = replacement.getText().toString();
            String error = SurveyRules.passwordError(after, client.user().email());
            if (before.trim().isEmpty()) current.setError("Введите текущий пароль.");
            else if (error != null) replacement.setError(error);
            else transact(save, () -> { client.changePassword(before, after, false); return null; },
                    ignored -> { toast("Пароль изменён"); menu(); });
        });
    }

    int passwordInput() { return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD; }

    LinearLayout scroll(String title, Runnable returnTo) {
        LinearLayout form = form();
        present(title, scrollView(form), returnTo);
        return form;
    }

    View inflate(int layout) { return getLayoutInflater().inflate(layout, content, false); }

    void present(String title, View screen, Runnable returnTo) {
        back = returnTo;
        toolbar.setTitle(title);
        toolbar.setNavigationIcon(returnTo == null ? null
                : AppCompatResources.getDrawable(this, androidx.appcompat.R.drawable.abc_ic_ab_back_material));
        toolbar.setNavigationContentDescription("Назад");
        toolbar.setNavigationOnClickListener(v -> {
            if (!busy && returnTo != null) returnTo.run();
        });
        content.removeAllViews();
        content.addView(screen, new FrameLayout.LayoutParams(-1, -1));
    }

    LinearLayout form() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(16));
        return form;
    }

    ScrollView scrollView(LinearLayout body) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    TextView line(LinearLayout parent, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Body1);
        view.setPadding(0, dp(4), 0, dp(4));
        parent.addView(view);
        return view;
    }

    void heading(LinearLayout parent, String text) {
        TextView view = line(parent, text);
        view.setTextAppearance(com.google.android.material.R.style.TextAppearance_MaterialComponents_Headline6);
        view.setPadding(0, dp(10), 0, dp(6));
        androidx.core.view.ViewCompat.setAccessibilityHeading(view, true);
    }

    Button button(LinearLayout parent, String text, Runnable click) {
        Button button = new MaterialButton(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(v -> { if (!busy) click.run(); });
        parent.addView(button);
        return button;
    }

    LinearLayout actions(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    Button weightedButton(LinearLayout row, String text, Runnable click) {
        Button button = button(row, text, click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMarginEnd(dp(4));
        button.setLayoutParams(p);
        return button;
    }

    EditText field(LinearLayout parent, String label, String value, int type, int maxLength) {
        TextView title = line(parent, label);
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        title.setLabelFor(field.getId());
        field.setInputType(type);
        field.setFilters(new InputFilter[] { new InputFilter.LengthFilter(maxLength) });
        field.setText(value);
        if ((type & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD) {
            field.setSaveEnabled(false);
        }
        parent.addView(field, new LinearLayout.LayoutParams(-1, -2));
        return field;
    }

    Spinner select(LinearLayout form, String label, List<String> options, int index) {
        TextView title = line(form, label);
        Spinner spinner = new Spinner(this);
        spinner.setId(View.generateViewId());
        title.setLabelFor(spinner.getId());
        ArrayAdapter<String> values = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, options);
        spinner.setAdapter(values);
        spinner.setMinimumHeight(dp(48));
        spinner.setSelection(index);
        form.addView(spinner, new LinearLayout.LayoutParams(-1, -2));
        return spinner;
    }

    CheckBox check(LinearLayout form, String label, boolean checked) {
        CheckBox view = new CheckBox(this);
        view.setText(label);
        view.setChecked(checked);
        form.addView(view);
        return view;
    }

    void confirm(String message, String action, Runnable confirm) {
        new MaterialAlertDialogBuilder(this).setMessage(message).setNegativeButton("Отмена", null)
                .setPositiveButton(action, (dialog, button) -> confirm.run()).show();
    }

    void message(String title, String message) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message)
                .setPositiveButton("Закрыть", null).show();
    }

    void dialog(String title, LinearLayout form, String action, Consumer<AlertDialog> save) {
        ScrollView scroll = scrollView(form);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this).setTitle(title)
                .setView(scroll).setNegativeButton("Отмена", null).setPositiveButton(action, null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (!busy) save.accept(dialog);
        });
    }

    <T> void request(retrofit2.Call<T> call, Consumer<T> success) {
        request(call, success, this::toast);
    }

    <T> void request(retrofit2.Call<T> call, Consumer<T> success, Consumer<String> failure) {
        run(() -> ApiFailure.execute(call), success, error -> {
            if (client.user() == null) goToLogin(); else failure.accept(error);
        });
    }

    <T> void transact(AlertDialog dialog, Work<T> task, Consumer<T> success) {
        setDialogBusy(dialog, true);
        run(task, result -> {
            dialog.dismiss();
            success.accept(result);
        }, error -> {
            setDialogBusy(dialog, false);
            if (client.user() == null) goToLogin(); else toast(error);
        });
    }

    private void setDialogBusy(AlertDialog dialog, boolean waiting) {
        dialog.setCancelable(!waiting);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!waiting);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!waiting);
    }

    <T> void page(LinearLayout row, Page<T> page, java.util.function.IntConsumer click) {
        row.removeAllViews();
        Button previous = weightedButton(row, "Назад", () -> click.accept(page.page() - 1));
        previous.setEnabled(!page.first());
        line(row, (page.totalPages() == 0 ? 0 : page.page() + 1) + " / " + page.totalPages());
        Button next = weightedButton(row, "Далее", () -> click.accept(page.page() + 1));
        next.setEnabled(!page.last());
    }

    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    static String value(EditText input) { return input.getText().toString().trim(); }

}
