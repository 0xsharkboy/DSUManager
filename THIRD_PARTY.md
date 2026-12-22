# Third-Party Components

## Shizuku SDK 12.2.0

- Project: https://github.com/RikkaApps/Shizuku
- License: Apache License 2.0
- Source: Maven Central `dev.rikka.shizuku:api`, `:provider`, `:aidl`, `:shared` 12.2.0
- Files: `app/libs/api-12.2.0.jar`, `provider-12.2.0.jar`, `aidl-12.2.0.jar`, `shared-12.2.0.jar`

Version 12.2.0 was chosen because 13.x removed `Shizuku.newProcess`; this project uses `IShizukuService.newProcess` (AIDL) to execute shell commands.

## References

- DSU Sideloader: https://github.com/VegaBobo/DSU-Sideloader
  - Native install uses the system `com.android.dynsystem` `VerificationActivity`, inspired by this project
- KernelSU: https://github.com/tiann/KernelSU
- Magisk: https://github.com/topjohnwu/Magisk
- APatch: https://github.com/bmax121/APatch
