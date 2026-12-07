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
- `GET /api/videos/{publicId}` — returns authoritative video metadata & engagement stats (`viewsCount`, `likesCount`, `bookmarksCount`/`savesCount`, `sharesCount`)
- `POST /api/videos/{publicId}/view` — records a real-time view and returns updated engagement stats
- `POST /api/videos/{publicId}/like` — toggles like for the current user and returns updated engagement stats
- `POST /api/videos/{publicId}/bookmark` — toggles bookmark/save and returns updated engagement stats
- `POST /api/videos/{publicId}/share` — records a share and returns updated engagement stats

## JapX Pulse V1 discovery & analytics routes (`/api/v1/...`)
- `GET /api/v1/feed/for-you` — hybrid personalized feed (40% Personal Interests, 20% Trending Topics, 15% New Creators, 15% Followed, 10% Surprise Discovery)
- `GET /api/v1/feed/following`
- `GET /api/v1/feed/trending`
- `GET /api/v1/topics`
- `GET /api/v1/topics/{id}/posts`
- `POST /api/v1/engagement/view`
- `POST /api/v1/engagement/like`
- `POST /api/v1/engagement/save`
- `POST /api/v1/engagement/share`
- `GET /api/v1/creators/{id}/analytics`
- `GET /api/v1/profile/me` & `PUT /api/v1/profile/me` — reads & persists user profile metadata and bio links
- `GET /api/v1/profile/followers` & `GET /api/v1/profile/following` — real-time followers and following lists
- `GET /api/v1/users/{handle}`, `POST /api/v1/users/{handle}/follow`, `DELETE /api/v1/users/{handle}/follow`

The API wraps responses in `ApiResponse` (`success`, `data`, `error`). The JWT filter accepts an `Authorization: Bearer <token>` header or auth cookie. JapX uses a real backend-issued JWT stored encrypted via Android Keystore (`JapXCloudSessionStore`).

## Production security finding from database migrations
The Vibely `V5__seed_data.sql` and `V6__reset_seed_user_passwords.sql` migrations configure demo seed accounts. Do not allow these accounts to remain active in production; apply a reviewed forward migration before opening public registration.
