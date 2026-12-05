# Smart Android

Smart is an unofficial Telegram client based on [Telegram for Android](https://github.com/DrKLO/Telegram) under its upstream GPL license.

The complete source is the upstream commit `5fc363df8fdccbe9bf636a4be1a958c2832f3cd5` (including recursive submodules), plus `smart-source.patch` in this repository. The Actions workflow reconstructs that source and compiles the standalone ARM64 APK.

Download `Smart-arm64-ci-test` from a successful run in [Actions](https://github.com/wang-store/tg/actions). The public APK is a build check with placeholder Telegram credentials and an ephemeral signing key. Production use requires your own Telegram API credentials, Firebase client configuration, and signing key.
