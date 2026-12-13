# Архитектура системы «Книжный магазин»

## 1. Контекст (C4 Context)
Система «Книжный магазин» обслуживает двух внешних пользователей: **Покупателя** (просмотр и оформление заказов книг) и **Менеджера магазина** (управление справочником покупателей и статусами оплаты `paid`). При создании заказа система отправляет уведомление во внешнюю систему **«Платёжный сервис»** (имитируется в логах `notify-service`).
![C4 Context](c4-context.png)

## 2. Контейнеры (C4 Container)
Система развёрнута в Docker Compose и состоит из 6 контейнеров:
- `gateway` (`nginx:1.27-alpine`, порт `8080`) — единая точка входа, ограничение скорости `5r/s` (`429`), скрытие версии сервера (`server_tokens off`), балансировка реплик.
- `buyers-service` (Spring Boot) — CRUD справочника покупателей (таблица `buyers`).
- `book-orders-service` (Spring Boot) — управление заказами книг (таблица `book_orders`), проверка покупателя через `GET /buyers/{id}`, кэширование в Redis (30 с) и вызов `POST /notify`.
- `notify-service` (Spring Boot) — приём и хранение уведомлений.
- `postgres` (`postgres:16-alpine`) — основная БД с томом `pgdata`.
- `redis` (`redis:7-alpine`) — кэш списка заказов.
![C4 Container](c4-container.png)

## 3. Компоненты (C4 Component)
Внутри `book-orders-service` выделены: `BookOrderController` (REST API и инвалидация кэша), `BookOrderRepository` (Spring Data JPA), `StringRedisTemplate` (ключ `book_orders:all`), а также два HTTP-клиента `RestClient` для связи с `buyers-service` и `notify-service`.
![C4 Component](c4-component.png)

## 4. Поток создания заказа (Sequence)
1. Клиент отправляет `POST /book-orders` на API Gateway (`:8080`).
2. Шлюз проксирует запрос в `book-orders-service`.
3. `book-orders-service` проверяет наличие покупателя через `GET /buyers/{id}` в `buyers-service`.
4. При ответе `200 OK` заказ сохраняется в PostgreSQL, ключ `book_orders:all` удаляется из Redis, а в `notify-service` уходит `POST /notify`.
5. Клиент получает ответ `201 Created` с данными созданного заказа.
![Request Flow](request-flow.png)

## 5. Ключевые решения и безопасность
- **Зачем Redis:** список заказов запрашивается чаще, чем изменяется. Кэширование JSON-ответа на 30 секунд (`X-Cache: MISS / HIT`) снижает нагрузку на PostgreSQL, а удаление ключа при `POST / PUT / DELETE` исключает выдачу устаревших данных.
- **Безопасность:** наружу открыт только порт `8080` шлюза; базы и сервисы находятся во внутренней сети `backend` (`internal: true`); контейнеры запускаются от непривилегированного пользователя `app`; пароли вынесены в `.env` (исключён из Git) и GitHub Secrets.
