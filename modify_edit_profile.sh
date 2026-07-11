awk '
/    var picture by remember \{ mutableStateOf\(initialProfilePicture\) \}/ {
    print $0
    print "    val context = androidx.compose.ui.platform.LocalContext.current"
    print "    val imagePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult("
    print "        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()"
    print "    ) { uri: android.net.Uri? ->"
    print "        if (uri != null) {"
    print "            picture = uri.toString()"
    print "        }"
    print "    }"
    next
}
/                OutlinedTextField\(/ {
    if (in_textfield == 0) {
        in_textfield = 1
    }
    print $0
    next
}
/                    value = picture,/ {
    if (in_textfield == 1) {
        is_picture_field = 1
    }
    print $0
    next
}
/                    modifier = Modifier.fillMaxWidth\(\)/ {
    if (is_picture_field == 1) {
        is_picture_field = 0
        in_textfield = 0
        print $0
        print "                )"
        print "                Button("
        print "                    onClick = { imagePickerLauncher.launch(\"image/*\") },"
        print "                    colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Gold500),"
        print "                    modifier = Modifier.fillMaxWidth()"
        print "                ) {"
        print "                    Icon(Icons.Default.Upload, contentDescription = \"Upload Picture\", modifier = Modifier.size(18.dp))"
        print "                    Spacer(modifier = Modifier.width(8.dp))"
        print "                    Text(\"Upload Avatar (PNG/JPEG)\")"
        print "                }"
        next_is_paren = 1
        next
    }
    print $0
    next
}
/                \)/ {
    if (next_is_paren == 1) {
        next_is_paren = 0
        next
    }
    print $0
    next
}
1' app/src/main/java/com/example/features/profile/ui/ProfileScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/ProfileScreen.kt
