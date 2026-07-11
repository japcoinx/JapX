awk '
/                    var isUploading by remember \{ mutableStateOf\(false\) \}/ {
    print "                    var musicCopyrightAccepted by remember { mutableStateOf(false) }"
    print $0
    next
}
/                    Button\(/ {
    if (in_button == 0) {
        print "                    Row("
        print "                        verticalAlignment = Alignment.CenterVertically,"
        print "                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable { musicCopyrightAccepted = !musicCopyrightAccepted }"
        print "                    ) {"
        print "                        Checkbox("
        print "                            checked = musicCopyrightAccepted,"
        print "                            onCheckedChange = { musicCopyrightAccepted = it },"
        print "                            colors = CheckboxDefaults.colors(checkedColor = Gold500, uncheckedColor = Slate500)"
        print "                        )"
        print "                        Spacer(modifier = Modifier.width(8.dp))"
        print "                        Text(\"I accept the music \uD83C\uDFB6 copyrights \u00A9\uFE0F\", color = Slate300, fontSize = 14.sp)"
        print "                    }"
        in_button = 1
    }
    print $0
    next
}
/enabled = !isUploading/ {
    print "                        enabled = (!isUploading || currentJob?.status == com.example.services.backend.UploadStatus.COMPLETED) && musicCopyrightAccepted"
    next
}
1' app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt
