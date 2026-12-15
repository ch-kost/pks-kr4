package ru.mirea.surveys.android.ui;

import android.text.InputType;
import android.util.Patterns;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import ru.mirea.surveys.android.model.SurveyModels.*;
import ru.mirea.surveys.android.net.ApiFailure;
import ru.mirea.surveys.android.util.SurveyRules;
import ru.mirea.surveys.android.util.UiText;

final class AdminScreens {
    private static final int TEXT = InputType.TYPE_CLASS_TEXT;
    private static final int PAGE_SIZE = 15;
    private final MainActivity ui;

    AdminScreens(MainActivity ui) { this.ui = ui; }

    void categories() {
        LinearLayout body = ui.scroll("Категории опросов", ui::menu);
        ui.button(body, "Обновить", this::categories);
        if (ui.client.user().admin()) ui.button(body, "Новая категория", () -> categoryForm(null));
        ui.request(ui.api.categories(false), data -> {
            if (data.isEmpty()) ui.line(body, "Категорий пока нет");
            for (Category category : data) {
                ui.heading(body, category.code() + " · " + category.name());
                ui.line(body, (category.active() ? "Включена" : "Отключена")
                        + (category.campaignYear() == null ? "" : " · " + category.campaignYear()));
                if (ui.client.user().admin()) {
                    LinearLayout actions = ui.actions(body);
                    ui.weightedButton(actions, "Изменить", () -> categoryForm(category));
                    ui.weightedButton(actions, category.active() ? "Отключить" : "Включить",
                            () -> ui.request(ui.api.categoryActive(category.id(), !category.active(),
                                    category.version()), updated -> categories()));
                }
            }
        });
    }

    private void categoryForm(Category category) {
        if (!ui.client.user().admin()) return;
        LinearLayout form = ui.form();
        EditText code = ui.field(form, "Код категории", category == null ? "" : category.code(), TEXT, 50);
        EditText name = ui.field(form, "Название", category == null ? "" : category.name(), TEXT, 200);
        EditText year = ui.field(form, "Год кампании", category == null || category.campaignYear() == null
                ? "" : category.campaignYear().toString(), InputType.TYPE_CLASS_NUMBER, 4);
        CheckBox active = ui.check(form, "Категория включена", category == null || category.active());
        ui.dialog(category == null ? "Новая категория" : "Изменить категорию", form, "Сохранить",
                dialog -> {
                    String categoryCode = MainActivity.value(code);
                    String categoryName = MainActivity.value(name);
                    String yearText = MainActivity.value(year);
                    if (categoryCode.isEmpty()) { code.setError("Укажите код"); return; }
                    Integer campaignYear = null;
                    if (!yearText.isEmpty()) {
                        try {
                            campaignYear = Integer.valueOf(yearText);
                        } catch (NumberFormatException ignored) {
                            year.setError("Укажите год от 2000 до 2100");
                            return;
                        }
                        if (campaignYear < 2000 || campaignYear > 2100) {
                            year.setError("Укажите год от 2000 до 2100");
                            return;
                        }
                    }
                    CategoryForm request = new CategoryForm(categoryCode, categoryName, campaignYear,
                            active.isChecked(), category == null ? null : category.version());
                    ui.transact(dialog, () -> ApiFailure.execute(category == null
                            ? ui.api.createCategory(request) : ui.api.updateCategory(category.id(), request)),
                            saved -> categories());
                });
    }

    void users(int page) {
        if (!ui.client.user().admin()) return;
        LinearLayout body = ui.scroll("Пользователи", ui::menu);
        LinearLayout actions = ui.actions(body);
        ui.weightedButton(actions, "Создать", () -> userForm(null, page));
        ui.weightedButton(actions, "Обновить", () -> users(page));
        ui.request(ui.api.users(page, PAGE_SIZE), result -> {
            if (result.content().isEmpty()) ui.line(body, "Пользователей пока нет");
            for (Account account : result.content()) {
                ui.heading(body, account.displayName());
                ui.line(body, account.email() + " · " + UiText.roles(account.roles()));
                ui.line(body, (account.enabled() ? "Включена" : "Отключена")
                        + (account.passwordChangeRequired() ? " · Требуется смена пароля" : ""));
                LinearLayout row = ui.actions(body);
                ui.weightedButton(row, "Изменить", () -> userForm(account, page));
                ui.weightedButton(row, "Сбросить пароль", () -> resetPassword(account, page));
            }
            ui.page(ui.actions(body), result, this::users);
        });
    }

    private void userForm(Account account, int page) {
        LinearLayout form = ui.form();
        boolean create = account == null;
        EditText email = ui.field(form, "Электронная почта", create ? "" : account.email(),
                TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 254);
        EditText name = ui.field(form, "Имя", create ? "" : account.displayName(), TEXT, 100);
        EditText password = create
                ? ui.field(form, "Временный пароль", "", ui.passwordInput(), 128) : null;
        CheckBox enabled = create ? null : ui.check(form, "Учётная запись включена", account.enabled());
        List<CheckBox> boxes = new ArrayList<>();
        ui.heading(form, "Роли");
        for (Role role : Role.values()) {
            boxes.add(ui.check(form, UiText.roles(Set.of(role)),
                    create ? role == Role.VIEWER : account.roles().contains(role)));
        }
        ui.dialog(create ? "Новый пользователь" : "Изменить пользователя", form, "Сохранить", dialog -> {
            String address = MainActivity.value(email);
            String displayName = MainActivity.value(name);
            if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                email.setError("Введите действительный адрес.");
                return;
            }
            if (displayName.isEmpty()) { name.setError("Укажите имя"); return; }
            Set<Role> roles = EnumSet.noneOf(Role.class);
            Role[] available = Role.values();
            for (int i = 0; i < available.length; i++) {
                if (boxes.get(i).isChecked()) roles.add(available[i]);
            }
            if (roles.isEmpty()) { ui.toast("Выберите хотя бы одну роль"); return; }
            if (create) createUser(dialog, page, password, address, displayName, roles);
            else {
                UpdateAccount payload = new UpdateAccount(address, displayName, enabled.isChecked(),
                        roles, account.version());
                ui.transact(dialog, () -> ApiFailure.execute(ui.api.updateUser(account.id(), payload)),
                        updated -> users(page));
            }
        });
    }

    private void createUser(AlertDialog dialog, int page, EditText password, String email,
                            String name, Set<Role> roles) {
        String temporary = password.getText().toString();
        String error = SurveyRules.passwordError(temporary, email);
        if (error != null) { password.setError(error); return; }
        CreateAccount payload = new CreateAccount(email, name, temporary, roles);
        ui.transact(dialog, () -> ApiFailure.execute(ui.api.createUser(payload)), created -> users(page));
    }

    private void resetPassword(Account account, int page) {
        LinearLayout form = ui.form();
        ui.line(form, account.email());
        EditText password = ui.field(form, "Новый временный пароль", "", ui.passwordInput(), 128);
        ui.dialog("Сброс пароля", form, "Сбросить", dialog -> {
            String temporary = password.getText().toString();
            String error = SurveyRules.passwordError(temporary, account.email());
            if (error != null) { password.setError(error); return; }
            ui.transact(dialog, () -> ApiFailure.execute(ui.api.resetPassword(account.id(),
                    new ResetPassword(temporary))), ignored -> users(page));
        });
    }

    void audit(String query, int page) {
        if (!ui.client.user().admin()) return;
        LinearLayout body = ui.scroll("Журнал аудита", ui::menu);
        EditText search = ui.field(body, "Поиск событий", query, TEXT, 250);
        ui.button(body, "Найти", () -> audit(MainActivity.value(search), 0));
        ui.request(ui.api.audit(query, page, PAGE_SIZE), result -> {
            if (result.content().isEmpty()) ui.line(body, "События не найдены");
            for (Audit event : result.content()) {
                ui.heading(body, event.summary());
                ui.line(body, UiText.date(event.occurredAt()) + " · "
                        + (event.actorEmail() == null ? "Система" : event.actorEmail()));
                ui.line(body, event.eventType() + " · " + event.entityType()
                        + (event.entityId() == null ? "" : " · " + event.entityId()));
                if (event.correlationId() != null) ui.line(body, "ID запроса: " + event.correlationId());
            }
            ui.page(ui.actions(body), result, index -> audit(query, index));
        });
    }
}
