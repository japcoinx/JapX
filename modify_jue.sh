awk '
/                        onTextOverlayChange = { textOverlay = it }/ {
    print $0
    print "                    )"
    print "                    "
    print "                    Spacer(modifier = Modifier.height(24.dp))"
    print "                    "
    print "                    val coroutineScope = rememberCoroutineScope()"
    print "                    var isUploading by remember { mutableStateOf(false) }"
    print "                    var uploadJobId by remember { mutableStateOf<String?>(null) }"
    print "                    val engine = remember { com.example.services.backend.SocialMediaEngine() }"
    print "                    val jobs by engine.uploadJobs.collectAsState()"
    print "                    val currentJob = jobs.find { it.jobId == uploadJobId }"
    print ""
    print "                    if (currentJob != null) {"
    print "                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {"
    print "                            Text(\"Status: ${currentJob.status}\", color = Slate50, fontSize = 16.sp)"
    print "                            LinearProgressIndicator("
    print "                                progress = { currentJob.progress / 100f },"
    print "                                modifier = Modifier.fillMaxWidth().height(8.dp).padding(vertical = 8.dp),"
    print "                                color = Gold500,"
    print "                                trackColor = Slate800,"
    print "                            )"
    print "                            Text(\"${currentJob.progress.toInt()}%\", color = Slate300, fontSize = 14.sp)"
    print "                        }"
    print "                    }"
    print ""
    print "                    Button("
    print "                        onClick = {"
    print "                            isUploading = true"
    print "                            coroutineScope.launch {"
    print "                                uploadJobId = engine.uploadVideo("
    print "                                    videoUri = selectedVideoUri.toString(),"
    print "                                    title = \"My Video\","
    print "                                    description = textOverlay,"
    print "                                    authorId = \"current_user\""
    print "                                )"
    print "                            }"
    print "                        },"
    print "                        modifier = Modifier.fillMaxWidth().height(56.dp),"
    print "                        colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),"
    print "                        enabled = !isUploading || currentJob?.status == com.example.services.backend.UploadStatus.COMPLETED"
    print "                    ) {"
    print "                        Text(if (currentJob?.status == com.example.services.backend.UploadStatus.COMPLETED) \"Uploaded Successfully!\" else \"Upload & Publish\", fontWeight = FontWeight.Bold, fontSize = 16.sp)"
    print "                    }"
    print "                    Spacer(modifier = Modifier.height(24.dp))"
    next
}
/                    VideoEditorComponent\(/ {
    skip_video_editor = 1
    print $0
    next
}
/                    \)/ {
    if (skip_video_editor == 1) {
        skip_video_editor = 0
        next
    }
}
skip_video_editor == 1 {
    print $0
    next
}
1' app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/JueUploadWizard.kt
