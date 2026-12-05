# JapX Android <-> Vibely API integration notes

## Confirmed routes in the Vibely Spring Boot backend
- `GET /actuator/health` — ALB & container health probe
- `GET /api/feed` — latest feed; supports `cursor`, `page`, `size`, and `sort` query parameters
- `GET /api/feed/for-you`
- `GET /api/feed/following` — requires an authenticated account
- `POST /api/videos` — creates a video/photo post (`ROLE_USER`)
- `POST /api/videos/upload/presign` — requests a single-object S3 upload URL (`ROLE_USER`, S3 enabled)
- `POST /api/videos/upload/presign-thumbnail` — requests an S3 presigned URL for thumbnails & photo posts
- `POST /api/videos/upload/multipart/initiate`
- `POST /api/videos/upload/multipart/presign-parts`
- `POST /api/videos/upload/multipart/complete`
- `POST /api/videos/upload/multipart/abort`
- `GET /api/videos/{publicId}`

The API wraps responses in `ApiResponse` (`success`, `data`, `error`). The JWT filter accepts an `Authorization: Bearer <token>` header or auth cookie. JapX uses a real backend-issued JWT stored encrypted via Android Keystore (`JapXCloudSessionStore`).

## Production security finding from database migrations
The Vibely `V5__seed_data.sql` and `V6__reset_seed_user_passwords.sql` migrations configure demo seed accounts. Do not allow these accounts to remain active in production; apply a reviewed forward migration before opening public registration.
