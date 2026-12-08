# API reference

The live, interactive version of this reference is available at **http://localhost:8081/swagger-ui.html** while the API is running.

## Conventions

| Topic | Rule |
|---|---|
| Base URL | `http://localhost:8081/api/v1` |
| Format | Request and response bodies are JSON (`Content-Type: application/json`) |
| Timestamps | `createdAt` and `updatedAt` are UTC in ISO-8601, e.g. `2026-12-08T10:15:30.123Z` |
| Dates | `dueDate` uses `yyyy-MM-dd`, e.g. `2026-12-31` |
| Created resources | `POST` returns `201 Created` and a `Location` header with the URL of the new resource |
| Tracing | Every response carries an `X-Request-Id` header; send your own to correlate client and server logs |
| Concurrency | `PUT` requests must include the `version` from your last read (see [Optimistic locking](#optimistic-locking)) |
| Errors | Every error uses one JSON format, see [error-handling.md](error-handling.md) |

## Endpoints

### Users

| Method | Path | Description | Success | Possible errors |
|---|---|---|---|---|
| `POST` | `/users` | Create a user | `201` | `400`, `409 DUPLICATE_RESOURCE` |
| `GET` | `/users` | List all users, ordered by id | `200` | — |
| `GET` | `/users/{id}` | Get one user | `200` | `404` |
| `PUT` | `/users/{id}` | Update name and email | `200` | `400`, `404`, `409 DUPLICATE_RESOURCE`, `409 VERSION_CONFLICT` |
| `DELETE` | `/users/{id}` | Delete a user who has no tasks | `204` | `404`, `409 RESOURCE_IN_USE` |
| `GET` | `/users/{id}/tasks` | List the user's tasks; optional `status` filter | `200` | `400`, `404` |

### Tasks

| Method | Path | Description | Success | Possible errors |
|---|---|---|---|---|
| `POST` | `/tasks` | Create a task | `201` | `400`, `404` (user) |
| `GET` | `/tasks` | Search tasks; all filters optional | `200` | `400` |
| `GET` | `/tasks/{id}` | Get one task | `200` | `404` |
| `PUT` | `/tasks/{id}` | Replace a task; can reassign it to another user | `200` | `400`, `404`, `409 VERSION_CONFLICT` |
| `PATCH` | `/tasks/{id}/status` | Change only the status | `200` | `400`, `404` |
| `DELETE` | `/tasks/{id}` | Delete a task | `204` | `404` |

### Search parameters for `GET /tasks`

| Parameter | Type | Example | Matches |
|---|---|---|---|
| `status` | enum | `TODO` | Tasks with exactly this status |
| `priority` | enum | `HIGH` | Tasks with exactly this priority |
| `userId` | number | `1` | Tasks assigned to this user |
| `search` | text | `demo` | Tasks whose title contains the text, ignoring case |

Filters can be combined; results are ordered by id.

```http
GET /api/v1/tasks?status=TODO&priority=HIGH&userId=1&search=demo
```

## Enumerations

| Field | Values | Default on create |
|---|---|---|
| `status` | `TODO`, `IN_PROGRESS`, `DONE` | `TODO` |
| `priority` | `LOW`, `MEDIUM`, `HIGH` | `MEDIUM` |

## Validation rules

| Field | Create user | Update user | Create task | Update task | Change status |
|---|---|---|---|---|---|
| `name` | required, max 100 | required, max 100 | | | |
| `email` | required, valid, max 255, unique | required, valid, max 255, unique | | | |
| `title` | | | required, max 200 | required, max 200 | |
| `description` | | | optional, max 2000 | optional, max 2000 | |
| `status` | | | optional | required | required |
| `priority` | | | optional | required | |
| `dueDate` | | | optional, not in the past | optional | |
| `userId` | | | required, existing user | required, existing user | |
| `version` | | required | | required | |

Notes:

- Emails are compared and stored in lower case, so `Gideon@Example.com` and `gideon@example.com` are the same user.
- A past `dueDate` is allowed on update, so overdue tasks can still be edited.
- Text values are trimmed; a name or title made only of spaces is rejected.

## Examples

### Create a user

```http
POST /api/v1/users
Content-Type: application/json

{ "name": "Gideon Samuel", "email": "gideon@example.com" }
```

```http
HTTP/1.1 201 Created
Location: /api/v1/users/1

{
  "id": 1,
  "name": "Gideon Samuel",
  "email": "gideon@example.com",
  "version": 0,
  "createdAt": "2026-12-08T10:15:30.123Z",
  "updatedAt": "2026-12-08T10:15:30.123Z"
}
```

### Create a task

```http
POST /api/v1/tasks
Content-Type: application/json

{
  "title": "Prepare sprint demo",
  "description": "Slides and a live walkthrough of the API",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "userId": 1
}
```

```http
HTTP/1.1 201 Created
Location: /api/v1/tasks/1

{
  "id": 1,
  "title": "Prepare sprint demo",
  "description": "Slides and a live walkthrough of the API",
  "status": "TODO",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "user": { "id": 1, "name": "Gideon Samuel" },
  "version": 0,
  "createdAt": "2026-12-08T10:16:02.456Z",
  "updatedAt": "2026-12-08T10:16:02.456Z"
}
```

`status` was not sent, so it defaults to `TODO`.

### Update a task

```http
PUT /api/v1/tasks/1
Content-Type: application/json

{
  "title": "Prepare sprint demo",
  "status": "IN_PROGRESS",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "userId": 1,
  "version": 0
}
```

The response contains the updated task with `"version": 1`.

### Change only the status

```http
PATCH /api/v1/tasks/1/status
Content-Type: application/json

{ "status": "DONE" }
```

### Delete a user who still has tasks

```http
DELETE /api/v1/users/1
```

```http
HTTP/1.1 409 Conflict

{
  "status": 409,
  "errorCode": "RESOURCE_IN_USE",
  "message": "User with id 1 still has tasks. Delete or reassign them first.",
  ...
}
```

## Optimistic locking

Users and tasks carry a `version` number that increases with every change. To update, send the `version` you last read:

1. Alice and Bob both read task 1 at `version: 0`.
2. Alice saves first. The task is now at `version: 1`.
3. Bob saves with `version: 0` and receives `409 VERSION_CONFLICT` instead of overwriting Alice's change.
4. Bob reads the task again, sees Alice's change and retries with `version: 1`.

`PATCH /tasks/{id}/status` does not require a version, because it changes a single field and is designed for quick status updates such as moving a card on a board.
