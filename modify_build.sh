awk '
/implementation\(libs.androidx.camera.camera2\)/ {
    print "  implementation(libs.androidx.camera.camera2)"
    next
}
/implementation\(libs.androidx.camera.core\)/ {
    print "  implementation(libs.androidx.camera.core)"
    next
}
/implementation\(libs.androidx.camera.lifecycle\)/ {
    print "  implementation(libs.androidx.camera.lifecycle)"
    next
}
/implementation\(libs.androidx.camera.view\)/ {
    print "  implementation(libs.androidx.camera.view)"
    next
}
/implementation\(libs.accompanist.permissions\)/ {
    print "  implementation(libs.accompanist.permissions)"
    next
}
/implementation\(libs.solana.sdk\)/ {
    print $0
    print "  implementation(libs.mlkit.barcode)"
    print "  implementation(libs.guava)"
    next
}
1' app/build.gradle.kts > temp.kts && mv temp.kts app/build.gradle.kts
