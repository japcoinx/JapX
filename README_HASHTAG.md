Extended the video feed component to support clickable hashtags in video descriptions and a search filter. 
- Created `HashtagText` composable using `ClickableText` and `buildAnnotatedString` to dynamically parse and make hashtags interactive.
- Filtered the feed videos based on the active `searchQuery`.
- Displayed a sticky top overlay to show the currently active search filter and allow the user to clear it and return to the main feed.
