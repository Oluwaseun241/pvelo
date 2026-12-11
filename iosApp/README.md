# Pvelo iOS app

This folder hosts the Xcode entry point that links the shared Compose Multiplatform framework (`Shared`).

## Setup (macOS + Xcode)

1. From the repo root, open the Gradle project in Android Studio / Fleet, or run:

   ```bash
   ./gradlew :shared:embedAndSignAppleFrameworkForXcode
   ```

2. Create an iOS App project in Xcode named `iosApp` (or open the scaffold below once generated on a Mac).

3. In Build Phases, add a Run Script that invokes Gradle with `EMBEDDED_TARGET_NAME` / Xcode env vars (Compose Multiplatform default script).

4. Import `Shared` and host `MainViewController()` from Kotlin.

Minimal SwiftUI bridge (create as `iosApp/ContentView.swift` on macOS):

```swift
import SwiftUI
import Shared

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea(.keyboard)
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
```

Linux CI cannot build the iOS target; use a Mac for `iosArm64` / simulator binaries.

## File picking

`shared` iOS uses **UIDocumentPicker** (import/copy) for **Add files**. Selected documents are copied under the app temp `pvelo-imports/` folder before compression. **Demo files** remains available for shell testing without the picker.

## Codecs (iosMain)

`engines` iOS has real paths (not stubs):

- Images via `UIImage` (HEIC → JPEG/PNG)
- ZIP / Office via zlib ZIP helpers
- PDF via PDFKit page rasterization
- Video via `AVAssetExportSession` (MP4; optional strip-audio)
