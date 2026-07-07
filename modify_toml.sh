awk '
/\[libraries\]/ {
    print "mlkit-barcode = { group = \"com.google.mlkit\", name = \"barcode-scanning\", version = \"17.2.0\" }"
    print "guava = { group = \"com.google.guava\", name = \"guava\", version = \"32.1.3-android\" }"
    print $0
    next
}
1' gradle/libs.versions.toml > temp.toml && mv temp.toml gradle/libs.versions.toml
