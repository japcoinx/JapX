awk '
/    override fun onCreate\(savedInstanceState: Bundle\?\)/ {
    print "    override fun onCreate(savedInstanceState: Bundle?) {"
    print "        super.onCreate(savedInstanceState)"
    print "        enableEdgeToEdge()"
    print "        com.example.core.data.ThemeManager.init(this)"
    print "        setContent {"
    print "            val currentThemeMode by com.example.core.data.ThemeManager.themeMode.collectAsState()"
    print "            val themeModeState = remember { mutableStateOf(currentThemeMode) }"
    print "            androidx.compose.runtime.LaunchedEffect(currentThemeMode) {"
    print "                themeModeState.value = currentThemeMode"
    print "            }"
    print "            CompositionLocalProvider(LocalThemeMode provides themeModeState) {"
    print "                MyApplicationTheme {"
    print "                    MainScreen()"
    print "                }"
    print "            }"
    print "        }"
    print "    }"
    in_oncreate = 1
    next
}
in_oncreate == 1 && /    }/ {
    in_oncreate = 0
    next
}
in_oncreate == 1 {
    next
}
1' app/src/main/java/com/example/MainActivity.kt > temp.kt && mv temp.kt app/src/main/java/com/example/MainActivity.kt
