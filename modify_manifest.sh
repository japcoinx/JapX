awk '
/<uses-permission android:name="android.permission.INTERNET" \/>/ {
    print $0
    print "    <uses-permission android:name=\"android.permission.CAMERA\" />"
    next
}
1' app/src/main/AndroidManifest.xml > temp.xml && mv temp.xml app/src/main/AndroidManifest.xml
