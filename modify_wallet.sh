awk '
/import androidx.compose.ui.unit.sp/ {
    print $0
    print "import androidx.compose.material.icons.filled.QrCodeScanner"
    print "import androidx.compose.foundation.layout.Row"
    print "import androidx.compose.material3.IconButton"
    next
}
/var address by remember { mutableStateOf\(""\) }/ {
    print $0
    print "    var showQRScanner by remember { mutableStateOf(false) }"
    next
}
/                    trailingIcon = \{ Icon\(Icons.Default.ContentPaste, contentDescription = "Paste", tint = Gold400\) \}/ {
    print "                    trailingIcon = {"
    print "                        Row {"
    print "                            IconButton(onClick = { showQRScanner = true }) {"
    print "                                Icon(Icons.Default.QrCodeScanner, contentDescription = \"Scan QR\", tint = Gold400)"
    print "                            }"
    print "                            IconButton(onClick = { /* Paste action */ }) {"
    print "                                Icon(Icons.Default.ContentPaste, contentDescription = \"Paste\", tint = Gold400)"
    print "                            }"
    print "                        }"
    print "                    }"
    next
}
/    if \(showConfirmModal\) \{/ {
    print "    if (showQRScanner) {"
    print "        QRScannerDialog("
    print "            onScanResult = { scannedAddress ->"
    print "                address = scannedAddress"
    print "            },"
    print "            onDismiss = { showQRScanner = false }"
    print "        )"
    print "    }"
    print ""
    print $0
    next
}
1' app/src/main/java/com/example/features/wallet/ui/WalletScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/wallet/ui/WalletScreen.kt
