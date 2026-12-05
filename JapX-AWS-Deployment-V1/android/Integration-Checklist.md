# Android Cloud Integration Checklist

Implemented in the JapX Android client:
1. `BuildConfig.API_BASE_URL` defaults to `https://api.japx.app/` for release builds (and supports `.env` / Secrets Panel override for staging).
2. Retrofit + OkHttp API client (`JapXCloudApiClient`) with `AuthInterceptor` backed by Android Keystore-encrypted `JapXCloudSessionStore`.
3. Single-object S3 presign (`POST /api/videos/upload/presign` -> direct S3 `PUT`) and multipart S3 upload (`initiate` -> `presign-parts` -> part `PUT` -> `complete` / `abort`) with real byte streaming progress.
4. Video & photo post creation (`POST /api/videos`) with server-derived identity (no `current_user` author override) and bounded status polling (`GET /api/videos/{publicId}`).
5. Offline draft preservation in Room (`VideoEntity.syncStatus = LOCAL_DRAFT`) when offline or unauthenticated, never mislabeling local drafts as cloud-published.
6. Live feed hydration from `GET /api/feed` (`for-you` / `following` / `latest`) with cursor/page pagination and graceful local fallback.
