Implemented a local user block management system. 
Features include:
- `BlockManager` state flow for in-memory handling of blocked users.
- `UserProfileComponent` hides videos and interaction buttons, offering an "Unblock User" button instead when viewed.
- `ChatListScreen` filters out blocked users dynamically.
- `ChatScreen` hides the message composer, preventing outgoing messages to blocked users.
