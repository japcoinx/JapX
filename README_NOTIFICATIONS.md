Implemented a notification center with the following features:
- In-memory `NotificationManager` using Kotlin StateFlow.
- Added a `NotificationsScreen` to view alerts for likes, comments, and messages.
- Updated the Bottom Navigation Bar in `MainActivity` with a bell icon for notifications.
- The bell icon displays a dynamic `BadgedBox` that tracks the real-time unread notification count.
