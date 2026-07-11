awk '
/    val currentJob = jobs.find \{ it.jobId == uploadJobId \}/ {
    print $0
    print "    val context = androidx.compose.ui.platform.LocalContext.current"
    print "    LaunchedEffect(currentJob?.status) {"
    print "        if (currentJob?.status == com.example.services.backend.UploadStatus.COMPLETED) {"
    print "            android.widget.Toast.makeText(context, \"Upload published successfully!\", android.widget.Toast.LENGTH_SHORT).show()"
    print "        }"
    print "    }"
    next
}
1' app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt
