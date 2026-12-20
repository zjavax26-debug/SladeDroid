# SladeDroid ZIP import and APK build

1. Upload exactly one project `.zip` file to the **repository root** (the same level as this `.github` folder) and commit it to `main`.
2. The `Import SladeDroid ZIP and build APK` workflow starts automatically.
3. It extracts the ZIP, copies the project files into the repository root, removes the uploaded ZIP, configures Release signing from GitHub Actions secrets, and commits the imported source.
4. It runs the Java core tests and builds Release APKs for the app and the sample plugin.
5. Download them from **Actions → workflow run → Artifacts → SladeDroid-Release-APKs**.

Upload one ZIP at a time. The ZIP may contain a single enclosing folder (for example `SladeDroid/`); the workflow detects the folder containing `settings.gradle` and imports its contents.

## Required repository secrets

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow needs `contents: write` permission so it can commit the extracted source. If its push is rejected, enable **Settings → Actions → General → Workflow permissions → Read and write permissions**.

To rebuild without uploading another ZIP, use **Actions → Import SladeDroid ZIP and build APK → Run workflow** after the source has been imported.

Keep the keystore and all four secret values private. Do not commit them to this repository.
