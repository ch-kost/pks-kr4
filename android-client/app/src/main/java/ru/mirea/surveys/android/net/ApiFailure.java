package ru.mirea.surveys.android.net;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.StringJoiner;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;
import ru.mirea.surveys.android.model.SurveyModels.ApiError;

public final class ApiFailure extends IOException {
    private final int status;

    private ApiFailure(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() { return status; }

    public static <T> T execute(Call<T> call) throws IOException {
        Response<T> response = call.execute();
        if (response.isSuccessful()) return response.body();
        String fallback = switch (response.code()) {
            case 401 -> "Неверные данные входа или истекла сессия.";
            case 403 -> "Недостаточно прав.";
            case 409 -> "Запись уже изменилась. Обновите экран.";
            case 429 -> "Слишком много попыток. Попробуйте позже.";
            default -> "Сервер вернул ошибку HTTP " + response.code();
        };
        try (ResponseBody errorBody = response.errorBody()) {
            if (errorBody != null) {
                ApiError error = new Gson().fromJson(errorBody.charStream(), ApiError.class);
                if (error != null && error.message() != null) {
                    StringJoiner message = new StringJoiner("\n").add(error.message());
                    if (error.validationErrors() != null) {
                        error.validationErrors().forEach((field, issue) -> message.add(field + ": " + issue));
                    }
                    fallback = message.toString();
                }
            }
        } catch (RuntimeException ignored) {
            // Отсутствие JSON не должно скрывать код HTTP.
        }
        throw new ApiFailure(response.code(), fallback);
    }
}
