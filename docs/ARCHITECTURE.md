# NexBuild Architecture

**NexBuild** — AI-Powered Android Development Studio  
Powered by **NexBrand** · © 2026 Nabil Rahman  
Package ID: `com.nabil.nexbuild`

## Layer Overview

| Layer | Package | Responsibilities |
| :--- | :--- | :--- |
| Security | `com.example.core.security` | Firebase App Check init (`configureAppCheck`), `SecretRedactor`, `PathSecurity` (Zip Slip guard), `KeystoreVault` (Android Keystore AES-GCM + RSA-2048 signing identities) |
| Persistence | `com.example.core.database` | Room database (`NexBuildDatabase`) for projects, snapshots, build records, artifacts, AI chat messages, and NELBE runtime component metadata |
| Storage | `com.example.core.storage` | Isolated project filesystem (`ProjectStorageManager`), Android templates, `SettingsPreferences` (DataStore), SHA-256 hashing, and `FileProvider` sharing/export |
| Importer | `com.example.importer` | Safe streaming ZIP extractor (`ZipProjectEngine`) with Zip Slip containment, bomb ratio guards, entry limits, and AGP/Gradle/Compose/dependency inspection |
| Gemini AI | `com.example.gemini` | Firebase AI Logic client (`NexBuildAiEngine`) using `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with split-timeout failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`) |
| NELBE Engine | `com.example.engine` | Device ABI/RAM/storage/thermal inspector, private runtime manager with SHA-256 verification, static pre-flight analyzer (`XmlPullParser`, delimiter checks, secret scan), sandboxed `ProcessBuilder` runner, and LCS `DiffEngine` |
| UI / MVVM | `com.example.ui.*` | 14 Jetpack Compose Material 3 screens, adaptive `NavigationBar`/`NavigationRail`, local `Space Grotesk`/`Inter`/`JetBrains Mono` typography, and syntax-highlighted multi-tab editor |

## NELBE Honest Execution Policy

1. Standard desktop glibc Linux SDK binaries are **never** assumed to execute natively on Android.
2. When an Android-compatible ARM64 toolchain is not yet installed inside NexBuild's private storage, NELBE performs real static pre-flight diagnostics (XML parsing, Gradle/Manifest verification, Kotlin/Java delimiter checks, secret scanning) and reports `TOOLCHAIN_MISSING` honestly — it never fabricates APK output.
3. Once a verified ARM64 toolchain bundle is imported via Runtime Manager, NELBE executes Gradle tasks in a sandboxed `ProcessBuilder` with stripped environment variables, capped heap memory, thermal guards, and cancellation support.

## Security Model

- Zero hardcoded API keys: Gemini calls route exclusively through Firebase AI Logic + App Check attestation.
- Automatic secret redaction before logs/code leave the device for Gemini diagnostics.
- Snapshot backup created automatically before applying any AI-proposed patch.
- Zero broad storage permissions: uses Android Storage Access Framework (`OpenDocument` / `CreateDocument`) and scoped `FileProvider`.
