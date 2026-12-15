# Система опросов

КР №4. Android-приложение на Java для создания и прохождения опросов. Есть аналитика, архив и обмен через CSV. Клиент работает с REST API на Spring Boot, данные хранятся в PostgreSQL.

## Запуск

1. Запустите Docker Desktop и выполните `run-backend.cmd`. Проверить сервер можно по адресу [localhost:8080/actuator/health](http://localhost:8080/actuator/health).
2. Откройте `android-client` в Android Studio с JDK 17 и Android SDK 37. Запустите конфигурацию `app` на эмуляторе.
3. Для первого входа возьмите логин и временный пароль администратора из `PKS-KR3/.env`. Этот файл создаётся при запуске сервера.

Сборка APK и запуск тестов из папки `android-client`:

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```
