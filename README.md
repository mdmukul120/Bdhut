# Bdhut
Hua

## CricPlay
Android source adapted from https://github.com/mdmukul120/Cricplay3. JDK 21, Android SDK 36.1, Gradle wrapper. See `.github/workflows/cricplay.yml` for signing and build commands. Configure KEYSTORE_BASE64 (alias upload), STORE_PASSWORD and KEY_PASSWORD as repository secrets for persistent signing; previews use disposable keys. GOOGLE_SERVICES_JSON is optional for Firebase. Never commit signing files. Open web/index.html for the separate local/HTTPS media player, not the Android catalog.
