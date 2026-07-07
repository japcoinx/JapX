awk '
/var selectedVideoUri/ {
    print $0
    print "    // Video Editor State"
    print "    var trimRange by remember { mutableStateOf(0f..100f) }"
    print "    var audioVolume by remember { mutableFloatStateOf(100f) }"
    print "    var textOverlay by remember { mutableStateOf(\"\") }"
    next
}
1' app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt
