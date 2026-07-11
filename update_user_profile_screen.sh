awk '
/        bio = "Digital creator & AI enthusiast \\nBuilding the future of short-form video",/ {
    print $0
    print "        websiteUrl = \"https://japcoinx.com\","
    next
}
1' app/src/main/java/com/example/features/profile/ui/UserProfileScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/UserProfileScreen.kt
