Implemented a 'Trending Now' sidebar component in the feed to increase content discoverability.

Features include:
- Computed the top 5 most used hashtags globally dynamically from the available video descriptions on the client side.
- Created `TrendingHashtagsSidebar` composable, providing an expandable and collapsible floating sidebar on the left side of the feed.
- Bound hashtag clicking to the search filter overlay to filter the feed videos securely to that hashtag topic.
