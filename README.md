# Трекер задач

Базы данных, ДЗ 2. Тема 14.

PostgreSQL хранит проекты, задачи, сотрудников, участие в проектах и сведения о репозиториях. Redis хранит карточки проектов на 60 секунд, число просмотров за час и рейтинг проектов по числу задач.

## Запуск

В папке проекта выполнить в PowerShell с запущенным Docker Desktop

```powershell
docker compose up -d --build
docker compose logs -f app
```

После строки «Демонстрация завершена.» приложение продолжает принимать запросы. В первом терминале оставить логи с SQL, во втором выполнять команды ниже. При первом запуске создаются проекты «Сайт» с тремя задачами и «Бот» с двумя. Повторный запуск сохраняет изменения в PostgreSQL.

Если нужно запустить Java отдельно, выполнить `docker compose up -d db redis` и запустить `TaskTrackerApplication` с JDK 17+ в IntelliJ IDEA. Локальные порты PostgreSQL и Redis - 55433 и 56379.

## Карточка проекта и просмотры

На новой базе у проекта «Сайт» идентификатор 1. Идентификаторы можно посмотреть через `GET /projects/top`. Для проверки кэша выполнить запросы подряд в течение минуты. Если карточку уже открывали, сначала дождаться истечения её TTL.

```powershell
curl.exe -s http://localhost:18080/projects/1
curl.exe -s http://localhost:18080/projects/1
docker compose exec redis redis-cli EXISTS projects::1
docker compose exec redis redis-cli TTL projects::1
docker compose exec redis redis-cli GET views:project:1
docker compose exec redis redis-cli TTL views:project:1
```

Оба запроса возвращают одну карточку. В кэш попадает DTO с полями `id`, `name` и `taskCount`. Каждый успешный GET увеличивает счётчик через INCR, включая попадания в кэш. Первый просмотр открывает окно на 3600 секунд. Остальные просмотры не продлевают его. После истечения срока отсчёт начинается заново.

## Рейтинг и изменение данных

```powershell
curl.exe -s "http://localhost:18080/projects/top?limit=2"
curl.exe -s http://localhost:18080/projects/1/rank
docker compose exec redis redis-cli ZREVRANGE ranking:projects 0 1 WITHSCORES
docker compose exec redis redis-cli ZREVRANK ranking:projects 1
```

В Sorted Set лежат только идентификаторы проектов и количество задач. Названия читаются из PostgreSQL. Первый проект получает индекс 0 в Redis и место 1 в REST.

Добавить задачу в первый проект и сразу проверить кэш и рейтинг

```powershell
curl.exe -s -X POST "http://localhost:18080/projects/1/tasks?title=CheckLogin"
docker compose exec redis redis-cli TTL projects::1
curl.exe -s http://localhost:18080/projects/1
docker compose exec redis redis-cli TTL projects::1
curl.exe -s http://localhost:18080/projects/1/rank
docker compose exec redis redis-cli ZREVRANGE ranking:projects 0 1 WITHSCORES
```

POST возвращает идентификатор задачи. Каждый повтор создаёт ещё одну задачу со статусом TODO. После успешной транзакции ZINCRBY увеличивает балл на единицу. Аннотация `@CacheEvict` сбрасывает карточку. Значение TTL -2 означает, что ключа нет.

## Результат проверки на новой базе

| Запрос | SELECT в логе | Результат |
| --- | --- | --- |
| Первый GET /projects/1 | 2 | Сайт, 3 задачи |
| Второй GET /projects/1 | 0 | Та же карточка, TTL 59 с, просмотров 2, TTL счётчика 3598 с |
| POST /projects/1/tasks?title=CheckLogin | 1 и затем INSERT | Создана задача 6, TTL карточки -2 |
| Следующий GET /projects/1 | 2 | Сайт, 4 задачи, TTL 60 с |

В логе первого GET и GET после изменения Hibernate выполнил одинаковые запросы. Между первым и вторым ответом новых строк SQL не появилось.

```sql
select p1_0.id,p1_0.name,p1_0.repository_id from projects p1_0 where p1_0.id=?
select t1_0.project_id,t1_0.id,t1_0.status,t1_0.title from tasks t1_0 where t1_0.project_id=?
```

До добавления задачи рейтинг содержал пары (1, 3) и (2, 2), после добавления - (1, 4) и (2, 2). Время жизни зависит от паузы между командами.

## Восстановление рейтинга

При запуске приложение заново считает задачи каждого проекта в PostgreSQL и записывает баллы через ZADD. Для проверки на учебном стенде задать рейтингу срок жизни в одну секунду. После истечения срока EXISTS вернёт 0. Перезапустить приложение и сравнить результат с SQL.

```powershell
docker compose exec redis redis-cli EXPIRE ranking:projects 1
Start-Sleep -Seconds 2
docker compose exec redis redis-cli EXISTS ranking:projects
docker compose restart app
docker compose logs -f app
```

После завершения демонстрации во втором терминале

```powershell
docker compose exec db psql -U student -d task_tracker -c "SELECT p.id, p.name, count(t.id) FROM projects p LEFT JOIN tasks t ON t.project_id = p.id GROUP BY p.id ORDER BY count(t.id) DESC;"
curl.exe -s "http://localhost:18080/projects/top?limit=2"
```

## Самопроверка

| Пункт | Класс или файл | Метод или настройка |
| --- | --- | --- |
| 1. Подключение | compose.yaml, application.yml, TaskTrackerApplication | redis:7.4.2-alpine, @EnableCaching |
| 2. Кэш DTO | ProjectService | getCard, addTask, ProjectCard |
| 3. Счётчик | ProjectController | getProject |
| 4. Рейтинг | ProjectRanking | rebuild, onTaskAdded, top, rank |
| 5. Демонстрация | DemoRunner, ProjectController | run, getProject, addTask, top, rank |

Остановить проект с сохранением данных PostgreSQL можно командой `docker compose stop`.
