awk '
/fun CreatePostTab\(\)/ {
    print "@Composable"
    print "fun CreatePostTab() {"
    print "    var musicCopyrightAccepted by remember { mutableStateOf(false) }"
    print "    var hasMedia by remember { mutableStateOf(false) }"
    in_create_post = 1
    next
}
/        Spacer\(modifier = Modifier.height\(32.dp\)\)/ {
    if (in_create_post) {
        print $0
        print "        if (hasMedia) {"
        print "            Row("
        print "                verticalAlignment = Alignment.CenterVertically,"
        print "                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable { musicCopyrightAccepted = !musicCopyrightAccepted }"
        print "            ) {"
        print "                Checkbox("
        print "                    checked = musicCopyrightAccepted,"
        print "                    onCheckedChange = { musicCopyrightAccepted = it },"
        print "                    colors = CheckboxDefaults.colors(checkedColor = Gold500, uncheckedColor = Slate500)"
        print "                )"
        print "                Spacer(modifier = Modifier.width(8.dp))"
        print "                Text(\"I accept the music \uD83C\uDFB6 copyrights \u00A9\uFE0F\", color = Slate300, fontSize = 14.sp)"
        print "            }"
        print "        }"
    } else {
        print $0
    }
    next
}
/            onClick = \{\},/ {
    if (in_create_post) {
        if (button_index == 0) {
            print "                onClick = { hasMedia = !hasMedia },"
            button_index++
            next
        } else if (button_index == 1) {
            print "                onClick = {},"
            button_index++
            next
        } else if (button_index == 2) {
            print "            onClick = {},"
            print "            enabled = !hasMedia || musicCopyrightAccepted,"
            button_index++
            next
        }
    }
    print $0
    next
}
/fun JunoAITab\(\)/ {
    in_create_post = 0
    print $0
    next
}
1' app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt
