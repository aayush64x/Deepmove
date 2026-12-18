# Slice 0 contract: Skeleton

## GET /api/health

Returns whether the backend is up and can reach the database.

Response `200`:

```json
{
  "status": "ok",
  "database": "ok"
}
```

If the database query fails, the response is still `200` but `database` is `"error"`.

## Ports

- Backend: http://localhost:8080
- Frontend dev server: http://localhost:5173, proxies `/api` to the backend.
