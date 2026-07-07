Implemented a content recommendation engine prioritizing similar video content in the feed.

Features include:
- `InteractionManager` state flow to record and track user interactions locally (`VIEW`, `LIKE`, `COMMENT`, `SHARE`).
- Keyword extraction from video descriptions, along with author preferences, calculating dynamic weights to measure implicit user interests.
- `RecommendationEngine` that intercepts the standard `VideoService` feed request to rank the video list dynamically based on the calculated interaction weights.
- Bound interaction logging seamlessly into the `TikTokVerticalFeedComponent`, ensuring real-time preference updates whenever the user scrolls, double-taps, or interacts with the sidebar.
