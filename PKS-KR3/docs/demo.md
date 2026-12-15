# Сценарий защиты КР №3

1. Запустить проект через `run.cmd`, показать два контейнера и состояние `UP`
   на `/actuator/health`. Показать `db/migration` и историю `flyway_schema_history`.
2. Показать 401 при чтении `GET /api/surveys` без токена. Войти администратором,
   заменить временный пароль и повторить запрос с access JWT.
3. Создать учётные записи с ролями `VIEWER` и `EDITOR`. После смены пароля
   показать чтение у обеих ролей и 403 при попытке создать опрос от `VIEWER`.
4. Открыть `GET /api/categories`. Под администратором создать категорию и показать,
   что её можно отключить через `PATCH /api/categories/{id}/active?active=false&version=0`.
5. Создать опрос, изменить его с актуальной `version`, повторить изменение
   со старой версией и получить 409. Показать фильтры, сортировку и страницы.
6. Добавить закреплённую заметку, изменить её, затем удалить. Опубликовать опрос,
   ответить на все вопросы и показать результаты. Повторная отправка даёт 409.
7. Добавить тег массовой операцией. Архивировать и восстановить опрос. Для
   окончательного удаления сначала архивировать тестовую запись и отправить
   `DELETE /api/surveys/{id}/permanent` от администратора с заголовком
   `X-Confirm-Delete: PERMANENTLY_DELETE`.
8. Выгрузить CSV с фильтром. У CSV нового опроса указать новый `externalId` и
   статус `DRAFT`. Отправить файл в preview, показать статистику строк, затем
   применить импорт. Режим `UPSERT_BY_EXTERNAL_ID` обновляет запись по коду.
9. Показать сводку, список учётных записей и журнал аудита. Сопоставить
   `X-Correlation-ID` ответа с записью журнала. Открыть Swagger.

## Минимальные команды для PowerShell

```powershell
$base = 'http://localhost:8080'
$credential = Get-Credential -UserName 'admin@surveys.local' -Message 'Пароль КР №3'
$body = @{email=$credential.UserName; password=$credential.GetNetworkCredential().Password; clientType='NATIVE'} | ConvertTo-Json
$session = Invoke-RestMethod "$base/api/auth/login" -Method Post -ContentType 'application/json' -Body $body
$headers = @{Authorization="Bearer $($session.accessToken)"}
Invoke-RestMethod "$base/api/auth/me" -Headers $headers
Invoke-RestMethod "$base/api/categories" -Headers $headers
$filter = [uri]::EscapeDataString('category:GENERAL status:ACTIVE anonymous:false target>=25')
Invoke-RestMethod "$base/api/surveys?q=$filter&page=0&size=5&sort=created,desc" -Headers $headers
Invoke-RestMethod "$base/api/analytics/summary" -Headers $headers
```

Сначала замените временный пароль на странице входа, если это первый запуск.
Для работы через Swagger авторизуйтесь текущим access JWT из `$session.accessToken`.
Сортировка опросов поддерживает `title`, `created`, `updated`, `target`,
`status`, `readiness`, `description` и `category`. Нумерация страниц с нуля,
размер страницы от 1 до 100. Для всех архивных и обычных записей используйте
`archived:all`, для архива — `archived:true`. Числовые операторы
`<`, `<=`, `=`, `>=`, `>`. По умолчанию архив скрыт.

Тело `POST /api/surveys`. Вместо `UUID-КАТЕГОРИИ` подставьте `id` из справочника.

```json
{
  "externalId": "DEMO-001",
  "title": "Формат занятий",
  "description": "Опрос участников курса",
  "categoryId": "UUID-КАТЕГОРИИ",
  "status": "DRAFT",
  "responseTarget": 75,
  "anonymous": false,
  "tags": ["обучение"],
  "questions": [
    {"text": "Какой формат удобнее?", "options": ["Очно", "Онлайн"]}
  ]
}
```

Для `PUT /api/surveys/{id}` передайте поля карточки и её текущую `version`.
Публикация — переход в `ACTIVE`. Для отправки ответов получите идентификаторы
через `GET /api/surveys/{id}/questions` и передайте массив
`[{"questionId":1,"optionId":2}]` в `POST /api/surveys/{id}/answers`.

| Действие | HTTP |
|---|---|
| Вход, обновление, выход | `POST /api/auth/login`, `/refresh`, `/logout` |
| Профиль и пароли | `GET /api/auth/me`, `POST /api/auth/change-password`, `/change-initial-password` |
| CRUD и архив | `GET/POST /api/surveys`, `GET/PUT/DELETE /api/surveys/{id}`, `POST /api/surveys/{id}/restore` |
| Массовые действия | `POST /api/surveys/bulk`, поля `ids` и `action`; дополнительные `status` или `tag` |
| Импорт и экспорт | `POST /api/surveys/import/preview`, `/import/apply`, `GET /api/surveys/export` |
| Заметки | `GET/POST /api/surveys/{id}/notes`, `PUT/DELETE /api/surveys/{id}/notes/{noteId}` |
| Справочник | `GET/POST /api/categories`, `PUT /api/categories/{id}`, `PATCH /api/categories/{id}/active` |
| Аналитика | `GET /api/analytics/summary` |
| Администрирование | `GET/POST /api/admin/users`, `PUT /api/admin/users/{id}`, `POST /api/admin/users/{id}/reset-password`, `GET /api/admin/audit` |

Для импорта выберите multipart-поле `file` в Swagger. CSV содержит заголовки
`externalId,description,title,category,status,responseTarget,anonymous,tags,questions`.
`questions` — JSON-массив вопросов внутри CSV-ячейки. Удобный шаблон даёт экспорт.
Массовые действия: `ARCHIVE`, `RESTORE`, `SET_STATUS`, `ADD_TAG`, `REMOVE_TAG`.
