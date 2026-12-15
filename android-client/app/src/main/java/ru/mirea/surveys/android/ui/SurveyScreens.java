package ru.mirea.surveys.android.ui;

import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import okhttp3.MultipartBody;
import ru.mirea.surveys.android.R;
import ru.mirea.surveys.android.model.SurveyModels.*;
import ru.mirea.surveys.android.net.ApiFailure;
import ru.mirea.surveys.android.ui.adapter.SurveyAdapter;
import ru.mirea.surveys.android.util.CsvFiles;
import ru.mirea.surveys.android.util.SurveyRules;
import ru.mirea.surveys.android.util.UiText;

final class SurveyScreens {
    private static final int TEXT = InputType.TYPE_CLASS_TEXT;
    private static final int MULTILINE = TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
    private static final String SORT = "title,asc";
    private static final int PAGE_SIZE = 10;
    private final MainActivity ui;
    private final Set<String> selected = new LinkedHashSet<>();
    private final ActivityResultLauncher<String[]> importPicker;
    private final ActivityResultLauncher<String> exportPicker;
    private String exportQuery = "";
    private String query = "";
    private int page;

    SurveyScreens(MainActivity ui) {
        this.ui = ui;
        importPicker = ui.registerForActivityResult(new ActivityResultContracts.OpenDocument(),
                this::pickImportMode);
        exportPicker = ui.registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"),
                this::saveCsv);
    }

    void restoreFileState(Bundle state) {
        if (state != null) exportQuery = state.getString("exportQuery", "");
    }

    void saveFileState(Bundle state) { state.putString("exportQuery", exportQuery); }

    void start() {
        query = "";
        page = 0;
        selected.clear();
        list();
    }

    private void list() {
        boolean editor = ui.client.user().editor();
        View view = ui.inflate(R.layout.survey_list);
        LinearLayout header = view.findViewById(R.id.list_header);
        LinearLayout footer = view.findViewById(R.id.list_footer);
        RecyclerView rows = view.findViewById(R.id.list);
        SwipeRefreshLayout swipe = view.findViewById(R.id.swipe);
        EditText search = ui.field(header, "Поиск и умный фильтр", query, TEXT, 500);
        search.setSingleLine(true);
        search.setHint("Например: status:ACTIVE target>=25");
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        Runnable runSearch = () -> {
            query = MainActivity.value(search);
            page = 0;
            selected.clear();
            android.view.inputmethod.InputMethodManager keyboard =
                    ui.getSystemService(android.view.inputmethod.InputMethodManager.class);
            keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
            list();
        };
        search.setOnEditorActionListener((field, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH || ui.busy) return false;
            runSearch.run();
            return true;
        });
        LinearLayout searchActions = ui.actions(header);
        ui.weightedButton(searchActions, "Найти", runSearch);
        ui.weightedButton(searchActions, "Фильтры", () -> filters(search, runSearch));
        Button bulk = editor ? addEditActions(header) : null;
        TextView summary = ui.line(header, "");
        Runnable changed = () -> {
            if (bulk != null) {
                bulk.setText(ui.getString(R.string.bulk_count, selected.size()));
                bulk.setEnabled(!selected.isEmpty());
            }
        };
        changed.run();
        SurveyAdapter adapter = new SurveyAdapter(selected, editor, survey -> {
            if (!ui.busy) detail(survey.id());
        }, changed);
        rows.setLayoutManager(new LinearLayoutManager(ui));
        rows.setAdapter(adapter);
        swipe.setOnRefreshListener(() -> {
            if (ui.busy) { swipe.setRefreshing(false); return; }
            load(adapter, swipe, summary, footer);
        });
        ui.present("Опросы", view, ui::menu);
        load(adapter, swipe, summary, footer);
    }

    private Button addEditActions(LinearLayout header) {
        LinearLayout actions = ui.actions(header);
        ui.weightedButton(actions, "Создать", () -> edit(null));
        Button bulk = ui.weightedButton(actions, "Массовые", this::bulk);
        Button csv = ui.weightedButton(actions, "CSV", () -> {});
        csv.setOnClickListener(v -> {
            if (ui.busy) return;
            PopupMenu menu = new PopupMenu(ui, csv);
            menu.inflate(R.menu.survey_actions);
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == R.id.action_import) {
                    importPicker.launch(new String[] { "text/csv", "text/plain", "application/vnd.ms-excel",
                            "application/octet-stream" });
                } else {
                    exportQuery = query;
                    exportPicker.launch("surveys.csv");
                }
                return true;
            });
            menu.show();
        });
        return bulk;
    }

    private void load(SurveyAdapter adapter, SwipeRefreshLayout swipe, TextView summary,
                      LinearLayout footer) {
        ui.request(ui.api.surveys(query, page, PAGE_SIZE, SORT), response -> {
            swipe.setRefreshing(false);
            if (response.content().isEmpty() && page > 0) {
                page = Math.max(0, response.totalPages() - 1);
                load(adapter, swipe, summary, footer);
                return;
            }
            adapter.submit(response.content());
            summary.setText(response.totalElements() == 0 ? ui.getString(R.string.surveys_empty)
                    : ui.getString(R.string.surveys_found, response.totalElements()));
            ui.page(footer, response, index -> {
                page = index;
                list();
            });
        }, error -> {
            swipe.setRefreshing(false);
            summary.setText(error);
        });
    }

    private void filters(EditText search, Runnable runSearch) {
        LinearLayout form = ui.form();
        ui.line(form, "Фильтр добавится к тексту поиска.");
        Spinner archive = ui.select(form, "Архив", List.of("Без архива", "Только архив", "Все опросы"), 0);
        ui.line(form, "Категория: category:GENERAL\nСтатус: status:ACTIVE\nАнонимность: anonymous:true"
                + "\nЦелевая доля: target>=25\nГотовность: readiness:HIGH\nТег: tag:обучение");
        ui.dialog("Умный фильтр", form, "Применить", dialog -> {
            String input = MainActivity.value(search).replaceAll(
                    "(?i)(^|\\s)(archived|архив):\\S+", " ").trim();
            String filter = switch (archive.getSelectedItemPosition()) {
                case 1 -> "archived:true";
                case 2 -> "archived:all";
                default -> "";
            };
            search.setText((input + " " + filter).trim());
            dialog.dismiss();
            runSearch.run();
        });
    }

    private void detail(String id) {
        LinearLayout body = ui.scroll("Карточка опроса", this::list);
        ui.request(ui.api.survey(id), survey -> {
            ui.heading(body, survey.title());
            if (survey.description() != null && !survey.description().trim().isEmpty()) ui.line(body, survey.description());
            ui.line(body, "Код: " + survey.externalId());
            ui.line(body, "Статус: " + UiText.status(survey.status()) + (survey.archived() ? " · Архив" : ""));
            ui.line(body, "Категория: " + (survey.categoryCode() == null ? "—" : survey.categoryCode()));
            ui.line(body, "Целевая доля: " + UiText.percent(survey.responseTarget()));
            ui.line(body, "Анонимный: " + (survey.anonymous() ? "да" : "нет"));
            ui.line(body, "Готовность: " + UiText.readiness(survey.readinessLevel()));
            ui.line(body, "Теги: " + (survey.tags().isEmpty() ? "—" : String.join(", ", survey.tags())));
            if (!survey.archived() && survey.status() == Status.ACTIVE) {
                ui.button(body, "Пройти опрос", () -> answer(survey));
            }
            ui.button(body, "Результаты", () -> results(survey));
            if (ui.client.user().editor()) {
                ui.button(body, "Изменить", () -> edit(survey));
                if (survey.archived()) {
                    ui.button(body, "Восстановить", () ->
                            ui.request(ui.api.restore(id), updated -> detail(id)));
                    if (ui.client.user().admin()) {
                        ui.button(body, "Удалить окончательно", () -> ui.confirm(
                                "Опрос и связанные данные будут удалены без возможности восстановления.",
                                "Удалить окончательно", () -> ui.request(ui.api.deleteSurvey(id), ignored -> {
                                    selected.remove(id);
                                    list();
                                })));
                    }
                } else {
                    ui.button(body, "В архив", () -> ui.confirm("Архивировать опрос?", "Архивировать",
                            () -> ui.request(ui.api.archive(id), updated -> detail(id))));
                }
                ui.heading(body, "Заметки");
                ui.button(body, "Добавить заметку", () -> noteEditor(survey.id(), null));
                ui.request(ui.api.notes(id), notes -> drawNotes(body, id, notes));
            }
        });
    }

    private void drawNotes(LinearLayout body, String id, List<Note> notes) {
        if (notes.isEmpty()) ui.line(body, "Заметок пока нет");
        User user = ui.client.user();
        for (Note note : notes) {
            ui.line(body, (note.pinned() ? "Закреплено · " : "") + note.authorName() + " · "
                    + UiText.date(note.createdAt()));
            ui.line(body, note.body());
            if (user.admin() || user.id().equals(note.authorId())) {
                LinearLayout actions = ui.actions(body);
                ui.weightedButton(actions, "Изменить", () -> noteEditor(id, note));
                ui.weightedButton(actions, "Удалить", () -> ui.confirm("Удалить заметку?", "Удалить",
                        () -> ui.request(ui.api.deleteNote(id, note.id()), ignored -> detail(id))));
            }
        }
    }

    private void noteEditor(String id, Note note) {
        LinearLayout form = ui.form();
        EditText body = ui.field(form, "Текст заметки", note == null ? "" : note.body(), MULTILINE, 4000);
        CheckBox pinned = ui.check(form, "Закрепить заметку", note != null && note.pinned());
        ui.dialog(note == null ? "Новая заметка" : "Изменить заметку", form, "Сохранить", dialog -> {
            String text = MainActivity.value(body);
            if (text.trim().isEmpty()) { body.setError("Введите текст"); return; }
            NoteForm payload = new NoteForm(text, pinned.isChecked(), note == null ? null : note.version());
            ui.transact(dialog, () -> ApiFailure.execute(note == null ? ui.api.createNote(id, payload)
                    : ui.api.updateNote(id, note.id(), payload)), updated -> detail(id));
        });
    }

    private void edit(Survey survey) {
        ui.request(ui.api.categories(false), choices -> showEditor(survey, choices));
    }

    private void showEditor(Survey survey, List<Category> choices) {
        boolean create = survey == null;
        LinearLayout body = ui.scroll(create ? "Новый опрос" : "Изменить опрос",
                create ? this::list : () -> detail(survey.id()));
        EditText code = ui.field(body, "Код опроса", create ? "" : survey.externalId(), TEXT, 100);
        EditText title = ui.field(body, "Название", create ? "" : survey.title(), TEXT, 200);
        EditText description = ui.field(body, "Описание", create ? "" : survey.description(), MULTILINE, 2000);
        if (!create && survey.status() != Status.DRAFT) {
            title.setEnabled(false);
            description.setEnabled(false);
        }
        List<String> names = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        names.add("Выберите категорию");
        ids.add(null);
        for (Category category : choices) {
            if (category.active()) {
                names.add(category.code() + " · " + category.name());
                ids.add(category.id());
            }
        }
        Spinner category = ui.select(body, "Категория", names, create ? 0
                : Math.max(0, ids.indexOf(survey.categoryId())));
        List<Status> statuses = create ? List.of(Status.DRAFT) : switch (survey.status()) {
            case DRAFT -> List.of(Status.DRAFT, Status.ACTIVE);
            case ACTIVE -> List.of(Status.ACTIVE, Status.CLOSED);
            case CLOSED -> List.of(Status.CLOSED);
        };
        Spinner status = ui.select(body, "Статус", statuses.stream().map(UiText::status).collect(java.util.stream.Collectors.toList()), 0);
        EditText target = ui.field(body, "Целевая доля ответов, %", create || survey.responseTarget() == null
                ? "" : survey.responseTarget().toPlainString(), InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL, 15);
        CheckBox anonymous = ui.check(body, "Анонимный опрос", !create && survey.anonymous());
        EditText tags = ui.field(body, "Теги через запятую", create ? "" : String.join(", ", survey.tags()),
                MULTILINE, 1100);
        List<QuestionInput> questions = new ArrayList<>();
        if (create) addQuestions(body, questions);
        ui.button(body, "Сохранить", () -> {
            if (MainActivity.value(code).isEmpty()) { code.setError("Укажите код"); return; }
            if (MainActivity.value(title).isEmpty()) { title.setError("Укажите название"); return; }
            if (category.getSelectedItemPosition() <= 0) { ui.toast("Выберите активную категорию."); return; }
            BigDecimal percent;
            Set<String> parsedTags;
            try {
                percent = SurveyRules.target(MainActivity.value(target));
            } catch (IllegalArgumentException ex) {
                target.setError("Введите число от 0 до 100.");
                return;
            }
            try {
                parsedTags = SurveyRules.tags(MainActivity.value(tags));
            } catch (IllegalArgumentException ex) {
                tags.setError(ex.getMessage());
                return;
            }
            List<QuestionDraft> drafts = create ? questions(questions) : null;
            if (create && drafts == null) return;
            SurveyForm request = new SurveyForm(MainActivity.value(code), MainActivity.value(title),
                    MainActivity.value(description), ids.get(category.getSelectedItemPosition()),
                    statuses.get(status.getSelectedItemPosition()), percent, anonymous.isChecked(),
                    parsedTags, create ? null : survey.version(), drafts);
            ui.request(create ? ui.api.createSurvey(request) : ui.api.updateSurvey(survey.id(), request),
                    saved -> detail(saved.id()));
        });
    }

    private record QuestionInput(LinearLayout section, EditText question, EditText options) {}

    private void addQuestions(LinearLayout body, List<QuestionInput> questions) {
        ui.heading(body, "Вопросы");
        LinearLayout section = new LinearLayout(ui);
        section.setOrientation(LinearLayout.VERTICAL);
        body.addView(section);
        appendQuestion(section, questions);
        ui.button(body, "Добавить вопрос", () -> {
            if (questions.size() >= 5) ui.toast("Допустимо не более пяти вопросов");
            else appendQuestion(section, questions);
        });
    }

    private void appendQuestion(LinearLayout section, List<QuestionInput> inputs) {
        LinearLayout group = new LinearLayout(ui);
        group.setOrientation(LinearLayout.VERTICAL);
        section.addView(group);
        EditText question = ui.field(group, "Текст вопроса", "", MULTILINE, 2000);
        EditText options = ui.field(group, "Варианты ответа, по одному на строку", "", MULTILINE, 3010);
        QuestionInput input = new QuestionInput(group, question, options);
        inputs.add(input);
        ui.button(group, "Убрать вопрос", () -> {
            if (inputs.size() == 1) ui.toast("Нужен хотя бы один вопрос");
            else {
                inputs.remove(input);
                section.removeView(input.section());
            }
        });
    }

    private List<QuestionDraft> questions(List<QuestionInput> inputs) {
        List<QuestionDraft> drafts = new ArrayList<>();
        for (QuestionInput input : inputs) {
            String text = MainActivity.value(input.question());
            if (text.isEmpty()) { input.question().setError("Введите вопрос"); return null; }
            List<String> options = java.util.Arrays.stream(MainActivity.value(input.options()).split("\\R"))
                    .map(String::trim).filter(value -> !value.isEmpty()).collect(java.util.stream.Collectors.toList());
            long distinct = options.stream().map(value -> value.toLowerCase(java.util.Locale.ROOT))
                    .distinct().count();
            if (options.size() < 2 || options.size() > 10 || distinct != options.size()
                    || options.stream().anyMatch(value -> value.length() > 300)) {
                input.options().setError("Нужны 2–10 разных вариантов до 300 символов.");
                return null;
            }
            drafts.add(new QuestionDraft(text, options));
        }
        return drafts;
    }

    private void answer(Survey survey) {
        LinearLayout body = ui.scroll(survey.title(), () -> detail(survey.id()));
        ui.request(ui.api.questions(survey.id()), questions -> {
            if (questions.isEmpty()) { ui.line(body, "Нет вопросов"); return; }
            List<RadioGroup> groups = new ArrayList<>();
            for (Question question : questions) {
                ui.heading(body, question.text());
                RadioGroup group = new RadioGroup(ui);
                for (Option option : question.options()) {
                    RadioButton radio = new RadioButton(ui);
                    radio.setId(View.generateViewId());
                    radio.setTag(option.id());
                    radio.setText(option.text());
                    group.addView(radio);
                }
                groups.add(group);
                body.addView(group);
            }
            ui.button(body, "Отправить ответы", () -> {
                List<Answer> answers = new ArrayList<>();
                for (int i = 0; i < groups.size(); i++) {
                    RadioButton checked = groups.get(i).findViewById(groups.get(i).getCheckedRadioButtonId());
                    if (checked == null) { ui.toast("Ответьте на все вопросы"); return; }
                    answers.add(new Answer(questions.get(i).id(), (Long) checked.getTag()));
                }
                ui.request(ui.api.submit(survey.id(), answers), ignored -> {
                    ui.toast("Ответы приняты");
                    detail(survey.id());
                });
            });
        });
    }

    private void results(Survey survey) {
        LinearLayout body = ui.scroll("Результаты опроса", () -> detail(survey.id()));
        ui.request(ui.api.results(survey.id()), results -> {
            if (results.isEmpty()) ui.line(body, "Нет результатов");
            Long question = null;
            for (SurveyResult result : results) {
                if (question == null || question != result.questionId()) {
                    ui.heading(body, result.question());
                    question = result.questionId();
                }
                ui.line(body, result.option() + " · " + result.answers());
            }
        });
    }

    private void bulk() {
        if (selected.isEmpty()) return;
        if (selected.size() > 500) { ui.toast("Выберите не более 500 опросов."); return; }
        LinearLayout body = ui.form();
        ui.line(body, "Выбрано опросов: " + selected.size());
        Spinner action = ui.select(body, "Действие",
                List.of("Архивировать", "Восстановить", "Изменить статус", "Добавить тег", "Удалить тег"), 0);
        List<String> labels = java.util.Arrays.stream(Status.values()).map(UiText::status).collect(java.util.stream.Collectors.toList());
        LinearLayout statusSection = new LinearLayout(ui);
        statusSection.setOrientation(LinearLayout.VERTICAL);
        body.addView(statusSection);
        Spinner status = ui.select(statusSection, "Новый статус", labels, 1);
        LinearLayout tagSection = new LinearLayout(ui);
        tagSection.setOrientation(LinearLayout.VERTICAL);
        body.addView(tagSection);
        EditText tag = ui.field(tagSection, "Тег", "", TEXT, 50);
        statusSection.setVisibility(View.GONE);
        tagSection.setVisibility(View.GONE);
        action.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int index, long id) {
                statusSection.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
                tagSection.setVisibility(index >= 3 ? View.VISIBLE : View.GONE);
            }
        });
        ui.dialog("Массовая операция", body, "Выполнить", dialog -> {
            BulkAction type = BulkAction.values()[action.getSelectedItemPosition()];
            boolean usesTag = type == BulkAction.ADD_TAG || type == BulkAction.REMOVE_TAG;
            if (usesTag && MainActivity.value(tag).isEmpty()) { tag.setError("Введите тег"); return; }
            BulkForm request = new BulkForm(Set.copyOf(selected), type,
                    type == BulkAction.SET_STATUS ? Status.values()[status.getSelectedItemPosition()] : null,
                    usesTag ? MainActivity.value(tag) : null);
            ui.transact(dialog, () -> ApiFailure.execute(ui.api.bulk(request)), result -> {
                selected.clear();
                list();
                StringBuilder details = new StringBuilder("Успешно: ").append(result.succeeded())
                        .append(" из ").append(result.requested()).append("\nОшибок: ").append(result.failures().size());
                for (BulkFailure failure : result.failures()) {
                    details.append("\n").append(failure.id()).append(" · ").append(failure.message());
                }
                ui.message("Результат операции", details.toString());
            });
        });
    }

    private void pickImportMode(Uri uri) {
        if (uri == null || ui.client.user() == null || !ui.client.user().editor()) return;
        LinearLayout form = ui.form();
        Spinner mode = ui.select(form, "Режим импорта",
                List.of("Только новые опросы", "Создать или обновить по коду опроса"), 0);
        ui.dialog("Импорт CSV", form, "Проверить", dialog -> {
            ImportMode type = ImportMode.values()[mode.getSelectedItemPosition()];
            ui.transact(dialog, () -> {
                MultipartBody.Part file = CsvFiles.read(ui.getContentResolver(), uri);
                return new CheckedCsv(file, type, ApiFailure.execute(ui.api.preview(file, type)));
            }, this::showPreview);
        });
    }

    private record CheckedCsv(MultipartBody.Part file, ImportMode mode, Preview preview) {}

    private void showPreview(CheckedCsv checked) {
        Preview preview = checked.preview();
        String summary = "Всего строк: " + preview.totalRows() + "\nКорректных: " + preview.validRows()
                + "\nОшибочных: " + preview.invalidRows() + issues(preview.issues());
        if (preview.invalidRows() > 0 || !preview.issues().isEmpty() || preview.validRows() == 0) {
            ui.message("Проверка CSV", summary);
            return;
        }
        ui.confirm(summary, "Импортировать", () ->
                ui.request(ui.api.apply(checked.file(), checked.mode()), result -> {
                    list();
                    ui.message("Импорт CSV", "Создано: " + result.created() + "\nОбновлено: "
                            + result.updated() + "\nПропущено: " + result.skipped() + issues(result.issues()));
                }));
    }

    private String issues(List<RowIssue> records) {
        StringBuilder text = new StringBuilder();
        for (RowIssue row : records) {
            text.append("\nСтрока ").append(row.row()).append(" · ").append(row.field())
                    .append(" · ").append(row.message());
        }
        return text.toString();
    }

    private void saveCsv(Uri uri) {
        if (uri == null || ui.client.user() == null || !ui.client.user().editor()) return;
        String filter = exportQuery;
        ui.run(() -> {
            CsvFiles.write(ui.getContentResolver(), uri, ApiFailure.execute(ui.api.export(filter)));
            return null;
        }, ignored -> ui.toast("CSV сохранён"), error -> {
            if (ui.client.user() == null) ui.goToLogin(); else ui.toast(error);
        });
    }
}
