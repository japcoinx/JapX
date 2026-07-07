Implemented QR Code Scanning in the Wallet Section.

Features include:
- Integrated CameraX and Google ML Kit Barcode Scanner (`com.google.mlkit:barcode-scanning`).
- Added the `android.permission.CAMERA` requirement to `AndroidManifest.xml` and handled permission request natively within Jetpack Compose using `rememberLauncherForActivityResult`.
- Created `QRScannerDialog` component providing a live camera preview within a Material 3 dialog bounds.
- Added a `QrCodeScanner` trailing icon button to the `OutlinedTextField` for the wallet address in `WalletScreen`, enabling quick capture of recipient addresses.
