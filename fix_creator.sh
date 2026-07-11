awk '
/    val context = androidx.compose.ui.platform.LocalContext.current/ {
    if (!context_added) {
        context_added = 1
        print $0
    }
    next
}
/        Button\(/ {
    in_button = 1
    print $0
    next
}
/            onClick = \{/ {
    if (in_button && juno_tab) {
        print "            onClick = {},"
        in_button = 0
        skip_toast = 1
        next
    }
    print $0
    next
}
/                android.widget.Toast.makeText\(context, "Post published successfully!", android.widget.Toast.LENGTH_SHORT\).show\(\)/ {
    if (skip_toast) {
        next
    }
    print $0
    next
}
/                hasMedia = false/ {
    if (skip_toast) {
        next
    }
    print $0
    next
}
/                musicCopyrightAccepted = false/ {
    if (skip_toast) {
        next
    }
    print $0
    next
}
/            \},/ {
    if (skip_toast) {
        skip_toast = 0
        next
    }
    print $0
    next
}
/fun JunoAITab\(\)/ {
    juno_tab = 1
    print $0
    next
}
1' app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt
