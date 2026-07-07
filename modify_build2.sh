awk '
/implementation\(libs.mlkit.barcode\)/ {
    print "  implementation(\"com.google.mlkit:barcode-scanning:17.2.0\")"
    next
}
/implementation\(libs.guava\)/ {
    print "  implementation(\"com.google.guava:guava:32.1.3-android\")"
    next
}
1' app/build.gradle.kts > temp.kts && mv temp.kts app/build.gradle.kts
