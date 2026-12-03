# HMS API error contract

Every error the API returns has one shape (`dto/ApiErrorResponse`, audit 2.4):

```json
{
  "success": false,
  "code": "VALIDATION_ERROR",
  "error": "Name is required",
  "message": "Name is required",
  "requestId": "6f1c…",
  "errors": { "name": "Name is required" }
}
```

| Field                | Meaning                                                                                                                                                                                                                                                                                      |
| -------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `success`            | always `false`                                                                                                                                                                                                                                                                               |
| `code`               | `ErrorCode`: `VALIDATION_ERROR` 400, `AUTHENTICATION_ERROR` 401, `AUTHORIZATION_ERROR` 403, `RESOURCE_NOT_FOUND` 404, `METHOD_NOT_ALLOWED` 405, `CONFLICT` 409, `RATE_LIMITED` 429, `UNEXPECTED_ERROR` 500, … The write gates add `LEGAL_ACCEPTANCE_REQUIRED`, `DEMO_ENDED`, `PLAN_EXPIRED`. |
| `error` / `message`  | the same human-readable sentence; screens show `error`                                                                                                                                                                                                                                       |
| `requestId`          | the correlation id, also in the server log                                                                                                                                                                                                                                                   |
| `errors` / `details` | only for field validation: field → message (`error` is the first of them)                                                                                                                                                                                                                    |
| `conflicts`          | only for a duplicate-phone registration: the existing patients                                                                                                                                                                                                                               |

Rules:

- **401 only means "not logged in"** (the frontend ends the session). Another facility's record is
  404, a role refusal 403, bad input 400. See `NoLogoutOnForbiddenTest`.
- A 500 never carries the exception's own text — only "An unexpected error occurred…"; the detail
  is in the server log under the `requestId`.
- Controllers throw typed exceptions (or use `util/ApiErrors.handle`); they never build an error
  body by hand or return an empty 4xx. `OneErrorShapeTest` guards the global handler.
