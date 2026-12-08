# Error handling

Clients only need to understand **one** error format, whatever went wrong.

## Error format

```json
{
  "timestamp": "2026-12-08T10:20:00.789Z",
  "status": 400,
  "error": "Bad Request",
  "errorCode": "VALIDATION_FAILED",
  "message": "Request has 2 invalid field(s)",
  "path": "/api/v1/users",
  "requestId": "3b1d9c2a-6f0e-4c55-9a8e-2f1c7d4b8e10",
  "fieldErrors": [
    { "field": "name", "message": "name is required" },
    { "field": "email", "message": "email must be a valid email address" }
  ]
}
```

| Field | Description |
|---|---|
| `timestamp` | When the error happened (UTC) |
| `status` | HTTP status code, repeated in the body for convenience |
| `error` | Standard HTTP reason phrase |
| `errorCode` | Stable, machine-readable code; clients should branch on this, not on `message` |
| `message` | Human-readable explanation |
| `path` | The URL that was called |
| `requestId` | Same value as the `X-Request-Id` response header; appears in every server log line of the request |
| `fieldErrors` | Only for `VALIDATION_FAILED`: one entry per invalid field |

Stack traces and internal details are never sent to clients.

## Error codes

| Status | `errorCode` | When | Example message |
|---|---|---|---|
| 400 | `VALIDATION_FAILED` | A body field breaks a validation rule | `Request has 2 invalid field(s)` |
| 400 | `MALFORMED_REQUEST` | The body is not valid JSON or contains an unknown value | `Invalid value 'FINISHED'. Allowed values: [TODO, IN_PROGRESS, DONE]` |
| 400 | `INVALID_PARAMETER` | A path or query parameter has the wrong type | `Invalid value 'abc' for parameter 'id'` |
| 404 | `RESOURCE_NOT_FOUND` | The user or task does not exist | `Task with id 99 was not found` |
| 404 | `ENDPOINT_NOT_FOUND` | The URL does not exist | `No endpoint GET /api/v1/projects` |
| 405 | `METHOD_NOT_ALLOWED` | The HTTP method is not supported on that URL | `Method PATCH is not allowed here. Allowed: [POST, GET]` |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | The body is not sent as JSON | `Content-Type 'text/plain;charset=UTF-8' is not supported. Use 'application/json'` |
| 409 | `DUPLICATE_RESOURCE` | The email is already used | `A user with email 'gideon@example.com' already exists` |
| 409 | `VERSION_CONFLICT` | The client sent an outdated `version` | `Task with id 1 was changed by someone else (you sent version 0, current version is 1). Get it again and retry.` |
| 409 | `RESOURCE_IN_USE` | Deleting a user who still has tasks | `User with id 1 still has tasks. Delete or reassign them first.` |
| 409 | `DATA_INTEGRITY_VIOLATION` | A database constraint rejected the change | `The request conflicts with existing data` |
| 503 | `SERVICE_UNAVAILABLE` | The database cannot be reached | `The service is temporarily unavailable. Please retry in a few seconds.` |
| 500 | `INTERNAL_ERROR` | Anything unexpected (logged with its stack trace) | `An unexpected error occurred. Quote the requestId when reporting this problem.` |

## How it works

All error handling lives in one class, [`GlobalExceptionHandler`](../src/main/java/com/growfin/taskapi/exception/GlobalExceptionHandler.java), annotated with `@RestControllerAdvice`. Controllers and services contain no `try`/`catch` for HTTP errors; they simply throw.

```
Service throws ResourceNotFoundException("Task", 99)
        │
        ▼
Spring looks for an @ExceptionHandler for that exception type
        │
        ▼
GlobalExceptionHandler.handleNotFound(...)
        │  builds ErrorResponse(timestamp, 404, "Not Found", RESOURCE_NOT_FOUND, message, path, requestId)
        ▼
Client receives 404 with the standard JSON body
```

### Custom exceptions

The service layer throws four small exceptions, all extending `RuntimeException`. Because they are unchecked, `@Transactional` rolls back the transaction automatically.

| Exception | Thrown when | Becomes |
|---|---|---|
| `ResourceNotFoundException` | A user or task id does not exist | `404 RESOURCE_NOT_FOUND` |
| `DuplicateResourceException` | An email is already used | `409 DUPLICATE_RESOURCE` |
| `VersionConflictException` | The client's `version` is outdated | `409 VERSION_CONFLICT` |
| `ResourceInUseException` | A user to be deleted still has tasks | `409 RESOURCE_IN_USE` |

### Framework exceptions

The handler also translates exceptions thrown by Spring, Jackson and the database driver:

| Exception | Cause | Becomes |
|---|---|---|
| `MethodArgumentNotValidException` | `@Valid` found invalid fields | `400 VALIDATION_FAILED` with `fieldErrors` |
| `HttpMessageNotReadableException` | Broken JSON or unknown enum value | `400 MALFORMED_REQUEST` |
| `MethodArgumentTypeMismatchException` | `/tasks/abc` or `?status=FINISHED` | `400 INVALID_PARAMETER` |
| `NoResourceFoundException` | Unknown URL | `404 ENDPOINT_NOT_FOUND` |
| `HttpRequestMethodNotSupportedException` | Wrong HTTP method | `405 METHOD_NOT_ALLOWED` |
| `HttpMediaTypeNotSupportedException` | Body not sent as JSON | `415 UNSUPPORTED_MEDIA_TYPE` |
| `ObjectOptimisticLockingFailureException` | Two updates hit the same row at the same moment | `409 VERSION_CONFLICT` |
| `DataIntegrityViolationException` | A database constraint rejected the change | `409 DATA_INTEGRITY_VIOLATION` |
| `CannotCreateTransactionException`, `DataAccessResourceFailureException` | Database unreachable | `503 SERVICE_UNAVAILABLE` |
| `Exception` (fallback) | Anything else | `500 INTERNAL_ERROR` |

## Logging

Every handled error is logged at `WARN` with the method, URL, status and message. Unexpected errors are logged at `ERROR` with the full stack trace. Each log line contains the request id:

```
2026-12-08 10:20:00.789  WARN [3b1d9c2a-6f0e-4c55-9a8e-2f1c7d4b8e10] c.g.t.exception.GlobalExceptionHandler   : GET /api/v1/tasks/99 -> 404 Task with id 99 was not found
```

When a user reports a problem, the `requestId` from the response finds every log line of that request.
