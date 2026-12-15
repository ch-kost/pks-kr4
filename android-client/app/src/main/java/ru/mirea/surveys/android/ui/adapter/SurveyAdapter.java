package ru.mirea.surveys.android.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import ru.mirea.surveys.android.R;
import ru.mirea.surveys.android.model.SurveyModels.Survey;
import ru.mirea.surveys.android.util.UiText;

public final class SurveyAdapter extends ListAdapter<Survey, SurveyAdapter.Row> {
    private final Set<String> selection;
    private final boolean editable;
    private final Consumer<Survey> open;
    private final Runnable selectionChanged;
    private static final DiffUtil.ItemCallback<Survey> CHANGES = new DiffUtil.ItemCallback<>() {
        @Override public boolean areItemsTheSame(@NonNull Survey before, @NonNull Survey after) {
            return before.id().equals(after.id());
        }

        @Override public boolean areContentsTheSame(@NonNull Survey before, @NonNull Survey after) {
            return before.equals(after);
        }
    };

    public SurveyAdapter(Set<String> selection, boolean editable, Consumer<Survey> open,
                         Runnable selectionChanged) {
        super(CHANGES);
        this.selection = selection;
        this.editable = editable;
        this.open = open;
        this.selectionChanged = selectionChanged;
    }

    public void submit(List<Survey> surveys) {
        submitList(surveys);
    }

    @NonNull @Override
    public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Row(LayoutInflater.from(parent.getContext()).inflate(R.layout.survey_row, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Row row, int position) {
        Survey survey = getItem(position);
        row.title.setText(survey.title());
        int summary = survey.archived() ? R.string.survey_row_archived : R.string.survey_row;
        row.summary.setText(row.itemView.getResources().getString(summary,
                survey.externalId(), UiText.status(survey.status())));
        row.selection.setVisibility(editable ? View.VISIBLE : View.GONE);
        row.selection.setContentDescription("Выбрать опрос «" + survey.title() + "»");
        row.selection.setOnCheckedChangeListener(null);
        row.selection.setChecked(selection.contains(survey.id()));
        row.selection.setOnCheckedChangeListener((button, checked) -> {
            if (checked) selection.add(survey.id()); else selection.remove(survey.id());
            selectionChanged.run();
        });
        row.description.setOnClickListener(v -> open.accept(survey));
    }

    static final class Row extends RecyclerView.ViewHolder {
        final CheckBox selection;
        final TextView title;
        final TextView summary;
        final View description;

        Row(View item) {
            super(item);
            selection = item.findViewById(R.id.selection);
            title = item.findViewById(R.id.row_title);
            summary = item.findViewById(R.id.row_summary);
            description = item.findViewById(R.id.row_text);
        }
    }
}
