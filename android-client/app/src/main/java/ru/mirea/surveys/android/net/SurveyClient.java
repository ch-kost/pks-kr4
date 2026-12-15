package ru.mirea.surveys.android.net;

import android.content.Context;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import ru.mirea.surveys.android.BuildConfig;
import ru.mirea.surveys.android.model.SurveyModels.*;
import ru.mirea.surveys.android.security.EncryptedTokenStore;

public final class SurveyClient {
    private static SurveyClient instance;
    private static final String AUTHORIZATION = "Authorization";
    private final Object sessionLock = new Object();
    private final EncryptedTokenStore store;
    private final SurveyApi auth;
    private final SurveyApi api;
    private final AtomicLong generation = new AtomicLong();
    private volatile Tokens memory;
    private record SessionRequest(long generation) {}

    public static synchronized SurveyClient get(Context context) {
        if (instance == null) instance = new SurveyClient(context.getApplicationContext());
        return instance;
    }

    private SurveyClient(Context context) {
        store = new EncryptedTokenStore(context);
        OkHttpClient transport = new OkHttpClient.Builder()
                .callTimeout(35, TimeUnit.SECONDS)
                .followRedirects(false)
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    return chain.proceed(request.newBuilder()
                            .header("X-Correlation-ID", UUID.randomUUID().toString()).build());
                }).build();
        auth = retrofit(transport);
        api = retrofit(transport.newBuilder()
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    Request authorized;
                    synchronized (sessionLock) {
                        Tokens current = memory;
                        if (current == null) throw new IOException("Войдите снова");
                        authorized = request.newBuilder()
                                .header(AUTHORIZATION, "Bearer " + current.accessToken())
                                .tag(SessionRequest.class, new SessionRequest(generation.get()))
                                .build();
                    }
                    return chain.proceed(authorized);
                })
                .authenticator((route, response) -> authenticate(response))
                .build());
    }

    private static SurveyApi retrofit(OkHttpClient http) {
        return new Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(http)
                .addConverterFactory(GsonConverterFactory.create()).build().create(SurveyApi.class);
    }

    private Request authenticate(Response response) {
        Request request = response.request();
        SessionRequest observed = request.tag(SessionRequest.class);
        if (response.priorResponse() != null || observed == null
                || request.url().encodedPath().endsWith("/auth/change-password")) return null;
        synchronized (sessionLock) {
            if (memory == null || observed.generation() != generation.get()) return null;
            String rejected = request.header(AUTHORIZATION);
            try {
                if (("Bearer " + memory.accessToken()).equals(rejected) && !refreshLocked()) return null;
                return request.newBuilder().header(AUTHORIZATION, "Bearer " + memory.accessToken()).build();
            } catch (IOException error) {
                return null;
            }
        }
    }

    public SurveyApi api() { return api; }
    public User user() {
        Tokens current = memory;
        return current == null ? null : current.user();
    }

    public boolean restore() throws IOException {
        synchronized (sessionLock) {
            return memory != null || refreshLocked();
        }
    }

    private boolean refreshLocked() throws IOException {
        String token = store.load();
        if (token == null) {
            clearLocked();
            return false;
        }
        try {
            saveLocked(ApiFailure.execute(auth.refresh(new Refresh(token))));
            return true;
        } catch (IOException | RuntimeException error) {
            clearLocked();
            if (error instanceof ApiFailure failure && (failure.status() == 401 || failure.status() == 403)) {
                return false;
            }
            throw error;
        }
    }

    public User login(String email, String password) throws IOException {
        synchronized (sessionLock) {
            Tokens issued = ApiFailure.execute(auth.login(new Login(email, password, "NATIVE")));
            generation.incrementAndGet();
            saveLocked(issued);
            return issued.user();
        }
    }

    public void logout() throws IOException {
        synchronized (sessionLock) {
            String token = store.load();
            clearLocked();
            if (token != null) ApiFailure.execute(auth.logout(new Refresh(token)));
        }
    }

    public void changePassword(String current, String password, boolean initial) throws IOException {
        User user = user();
        if (user == null) throw new IOException("Войдите снова");
        if (initial) {
            ApiFailure.execute(api.changeInitialPassword(new InitialPassword(password)));
        } else {
            user = ApiFailure.execute(api.me());
            ApiFailure.execute(api.changePassword(new ChangePassword(current, password)));
        }
        synchronized (sessionLock) {
            clearLocked();
            Tokens issued = ApiFailure.execute(auth.login(new Login(user.email(), password, "NATIVE")));
            saveLocked(issued);
        }
    }

    private void saveLocked(Tokens issued) throws IOException {
        if (issued == null || issued.accessToken() == null || issued.refreshToken() == null
                || issued.user() == null) {
            throw new IOException("Сервер вернул неполные данные сессии");
        }
        store.save(issued.refreshToken());
        memory = issued;
    }

    private void clearLocked() {
        generation.incrementAndGet();
        memory = null;
        store.clear();
    }
}
